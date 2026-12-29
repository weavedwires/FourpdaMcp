package ru.daniil4jk.ai.fourpda.store;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;

/**
 * SQLite cache of one topic ({@code <cacheDir>/<topicId>.sqlite}): every post
 * fetched from the forum is kept whole — id, number, author, date, markdown
 * text — plus the many-to-many links table "post references post", the id to
 * number index and a few topic facts (title, forum, total, saved_at).
 */
public class TopicStore implements AutoCloseable {

    public record PostRecord(long pid, int number, String author, String date, String text,
                             Set<Integer> references) {
    }

    private final Connection connection;

    private TopicStore(Connection connection) {
        this.connection = connection;
        initialise();
    }

    public static TopicStore open(Path directory, int topicId) {
        try {
            Files.createDirectories(directory);
            Path file = directory.resolve(topicId + ".sqlite");
            return new TopicStore(DriverManager.getConnection("jdbc:sqlite:" + file));
        } catch (SQLException | IOException e) {
            throw new IllegalStateException("cannot open cache in " + directory + ": " + e.getMessage(), e);
        }
    }

    private void initialise() {
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode=WAL");
            statement.execute("PRAGMA synchronous=NORMAL");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS posts (
                        pid      INTEGER PRIMARY KEY,
                        number   INTEGER NOT NULL,
                        author   TEXT NOT NULL,
                        date     TEXT NOT NULL,
                        text     TEXT NOT NULL,
                        saved_at INTEGER NOT NULL
                    )""");
            statement.execute("CREATE INDEX IF NOT EXISTS posts_number ON posts(number)");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS links (
                        post_number INTEGER NOT NULL,
                        ref_number  INTEGER NOT NULL,
                        PRIMARY KEY (post_number, ref_number)
                    )""");
            statement.execute("CREATE TABLE IF NOT EXISTS ids (pid INTEGER PRIMARY KEY, number INTEGER NOT NULL)");
            statement.execute("CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
        } catch (SQLException e) {
            throw new IllegalStateException("cannot initialise cache: " + e.getMessage(), e);
        }
    }

    public synchronized void savePosts(Collection<PostRecord> posts) {
        if (posts.isEmpty()) {
            return;
        }
        try {
            connection.setAutoCommit(false);
            try (PreparedStatement upsert = connection.prepareStatement("""
                            INSERT INTO posts(pid, number, author, date, text, saved_at)
                            VALUES (?, ?, ?, ?, ?, ?)
                            ON CONFLICT(pid) DO UPDATE SET
                                number = excluded.number,
                                author = excluded.author,
                                date = excluded.date,
                                text = excluded.text,
                                saved_at = excluded.saved_at""");
                 PreparedStatement clearLinks = connection.prepareStatement("DELETE FROM links WHERE post_number = ?");
                 PreparedStatement insertLink = connection.prepareStatement(
                         "INSERT OR IGNORE INTO links(post_number, ref_number) VALUES (?, ?)")) {
                long now = System.currentTimeMillis();
                for (PostRecord post : posts) {
                    upsert.setLong(1, post.pid());
                    upsert.setInt(2, post.number());
                    upsert.setString(3, post.author());
                    upsert.setString(4, post.date());
                    upsert.setString(5, post.text());
                    upsert.setLong(6, now);
                    upsert.addBatch();
                    clearLinks.setInt(1, post.number());
                    clearLinks.addBatch();
                    for (int reference : post.references()) {
                        insertLink.setInt(1, post.number());
                        insertLink.setInt(2, reference);
                        insertLink.addBatch();
                    }
                }
                upsert.executeBatch();
                clearLinks.executeBatch();
                insertLink.executeBatch();
            }
            connection.commit();
        } catch (SQLException e) {
            rollbackQuietly();
            throw new IllegalStateException("cannot save posts: " + e.getMessage(), e);
        } finally {
            setAutoCommit(true);
        }
    }

    public synchronized Optional<PostRecord> byNumber(int number) {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT pid, number, author, date, text FROM posts WHERE number = ? ORDER BY saved_at DESC LIMIT 1")) {
            statement.setInt(1, number);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? Optional.of(record(row)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("cannot read post " + number + ": " + e.getMessage(), e);
        }
    }

    public synchronized Optional<PostRecord> byPid(long pid) {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT pid, number, author, date, text FROM posts WHERE pid = ?")) {
            statement.setLong(1, pid);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? Optional.of(record(row)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("cannot read post id " + pid + ": " + e.getMessage(), e);
        }
    }

    public synchronized List<PostRecord> all() {
        Map<Integer, Set<Integer>> links = new HashMap<>();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT post_number, ref_number FROM links")) {
            while (rows.next()) {
                links.computeIfAbsent(rows.getInt(1), key -> new LinkedHashSet<>()).add(rows.getInt(2));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("cannot read links: " + e.getMessage(), e);
        }
        List<PostRecord> posts = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "SELECT pid, number, author, date, text FROM posts ORDER BY number, saved_at")) {
            while (rows.next()) {
                int number = rows.getInt("number");
                posts.add(new PostRecord(rows.getLong("pid"), number, rows.getString("author"),
                        rows.getString("date"), rows.getString("text"),
                        links.getOrDefault(number, Set.of())));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("cannot read posts: " + e.getMessage(), e);
        }
        return posts;
    }

    public synchronized int count() {
        try (Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery("SELECT COUNT(*) FROM posts")) {
            row.next();
            return row.getInt(1);
        } catch (SQLException e) {
            throw new IllegalStateException("cannot count posts: " + e.getMessage(), e);
        }
    }

    public synchronized int linkCount() {
        try (Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery("SELECT COUNT(*) FROM links")) {
            row.next();
            return row.getInt(1);
        } catch (SQLException e) {
            throw new IllegalStateException("cannot count links: " + e.getMessage(), e);
        }
    }

    public synchronized void setMeta(String key, String value) {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO meta(key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value")) {
            statement.setString(1, key);
            statement.setString(2, value);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("cannot save meta " + key + ": " + e.getMessage(), e);
        }
    }

    public synchronized Optional<String> meta(String key) {
        try (PreparedStatement statement = connection.prepareStatement("SELECT value FROM meta WHERE key = ?")) {
            statement.setString(1, key);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? Optional.of(row.getString(1)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("cannot read meta " + key + ": " + e.getMessage(), e);
        }
    }

    public synchronized void saveIds(Map<Long, Integer> pairs) {
        if (pairs.isEmpty()) {
            return;
        }
        try {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO ids(pid, number) VALUES (?, ?) ON CONFLICT(pid) DO UPDATE SET number = excluded.number")) {
                for (Map.Entry<Long, Integer> pair : pairs.entrySet()) {
                    statement.setLong(1, pair.getKey());
                    statement.setInt(2, pair.getValue());
                    statement.addBatch();
                }
                statement.executeBatch();
            }
            connection.commit();
        } catch (SQLException e) {
            rollbackQuietly();
            throw new IllegalStateException("cannot save ids: " + e.getMessage(), e);
        } finally {
            setAutoCommit(true);
        }
    }

    public synchronized int idCount() {
        try (Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery("SELECT COUNT(*) FROM ids")) {
            row.next();
            return row.getInt(1);
        } catch (SQLException e) {
            throw new IllegalStateException("cannot count ids: " + e.getMessage(), e);
        }
    }

    public synchronized Map<Long, Integer> ids() {
        Map<Long, Integer> pairs = new LinkedHashMap<>();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT pid, number FROM ids")) {
            while (rows.next()) {
                pairs.put(rows.getLong(1), rows.getInt(2));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("cannot read ids: " + e.getMessage(), e);
        }
        return pairs;
    }

    public synchronized OptionalInt numberByPid(long pid) {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT number FROM ids WHERE pid = ? UNION ALL SELECT number FROM posts WHERE pid = ? LIMIT 1")) {
            statement.setLong(1, pid);
            statement.setLong(2, pid);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? OptionalInt.of(row.getInt(1)) : OptionalInt.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("cannot read number of " + pid + ": " + e.getMessage(), e);
        }
    }

    public synchronized OptionalLong pidByNumber(int number) {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT pid FROM ids WHERE number = ? UNION ALL SELECT pid FROM posts WHERE number = ? LIMIT 1")) {
            statement.setInt(1, number);
            statement.setInt(2, number);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? OptionalLong.of(row.getLong(1)) : OptionalLong.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("cannot read pid of " + number + ": " + e.getMessage(), e);
        }
    }

    @Override
    public synchronized void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw new IllegalStateException("cannot close cache: " + e.getMessage(), e);
        }
    }

    private PostRecord record(ResultSet row) throws SQLException {
        int number = row.getInt("number");
        return new PostRecord(row.getLong("pid"), number, row.getString("author"), row.getString("date"),
                row.getString("text"), references(number));
    }

    private Set<Integer> references(int number) throws SQLException {
        Set<Integer> references = new LinkedHashSet<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT ref_number FROM links WHERE post_number = ?")) {
            statement.setInt(1, number);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    references.add(rows.getInt(1));
                }
            }
        }
        return references;
    }

    private void rollbackQuietly() {
        try {
            connection.rollback();
        } catch (SQLException ignored) {
            // nothing to roll back
        }
    }

    private void setAutoCommit(boolean value) {
        try {
            connection.setAutoCommit(value);
        } catch (SQLException ignored) {
            // connection already closed
        }
    }
}
