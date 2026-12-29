package ru.daniil4jk.ai.fourpda;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.daniil4jk.ai.fourpda.fetch.HttpPageFetcher;
import ru.daniil4jk.ai.fourpda.fetch.ParallelPageLoader;
import ru.daniil4jk.ai.fourpda.fetch.RetryGate;
import ru.daniil4jk.ai.fourpda.mcp.FourpdaMcpServer;
import ru.daniil4jk.ai.fourpda.service.TopicService;

import java.util.concurrent.CountDownLatch;

public class FourpdaMcpApplication {

    private static final Logger log = LoggerFactory.getLogger(FourpdaMcpApplication.class);

    public static void main(String[] args) throws Exception {
        ServerConfig config = ServerConfig.fromEnvironment();
        ObjectMapper objectMapper = new ObjectMapper();
        RetryGate gate = new RetryGate(config.maxRateLimitWait());
        ParallelPageLoader loader = new ParallelPageLoader(
                new HttpPageFetcher(config.requestTimeout(), gate, config.proxyAddress().orElse(null)),
                config.threads(), gate);
        Runtime.getRuntime().addShutdownHook(new Thread(loader::close, "fourpda-fetch-shutdown"));

        TopicService service = new TopicService(loader, config.cacheTtl(), config.cacheDir());

        log.info("Starting MCP server (stdio transport), threads={}, timeout={}, cacheTtl={}, maxWait={}, proxy={}, cache={}",
                config.threads(), config.requestTimeout(), config.cacheTtl(), config.maxRateLimitWait(),
                config.proxyAddress().map(Object::toString).orElse("NO_PROXY"), config.cacheDir());
        FourpdaMcpServer server = new FourpdaMcpServer(service, objectMapper);
        server.create();

        new CountDownLatch(1).await();
    }
}
