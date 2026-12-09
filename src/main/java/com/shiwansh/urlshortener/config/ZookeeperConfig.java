package com.shiwansh.urlshortener.config;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.apache.zookeeper.CreateMode;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.Watcher;
import org.apache.zookeeper.ZooDefs;
import org.apache.zookeeper.ZooKeeper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Manages ZooKeeper client connections and ensures distributed counter znodes exist on startup.
 */
@Component
public class ZookeeperConfig {

    private static final Logger log = LoggerFactory.getLogger(ZookeeperConfig.class);
    private static final String[] COUNTER_PATHS = {"/counter/node1", "/counter/node2", "/counter/node3"};
    private static final long OFFSET_STEP = 1_000_000L;
    private static final int MAX_RETRIES = 5;
    private static final long RETRY_DELAY_MS = 10_000L;

    public record ZookeeperNode(String path, long offset, ZooKeeper client) {}

    private final String zookeeperUrls;
    private final int sessionTimeoutMs;
    private final List<ZookeeperNode> nodes = new ArrayList<>();

    public ZookeeperConfig(
            @Value("${app.zookeeper.urls:localhost:2181}") String zookeeperUrls,
            @Value("${app.zookeeper.session-timeout-ms:30000}") int sessionTimeoutMs) {
        this.zookeeperUrls = zookeeperUrls;
        this.sessionTimeoutMs = sessionTimeoutMs;
    }

    @PostConstruct
    public void init() throws Exception {
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                log.info("ZooKeeper initialization attempt {}/{}", attempt, MAX_RETRIES);
                connectAll();
                initializeZNodes();
                log.info("All ZooKeeper counter nodes initialized");
                return;
            } catch (Exception ex) {
                log.warn("ZooKeeper initialization attempt {} failed: {}", attempt, ex.getMessage());
                closeAll();
                if (attempt == MAX_RETRIES) {
                    throw ex;
                }
                Thread.sleep(RETRY_DELAY_MS);
            }
        }
    }

    private void connectAll() throws IOException, InterruptedException {
        String[] urls = zookeeperUrls.split(",");
        for (int i = 0; i < urls.length && i < COUNTER_PATHS.length; i++) {
            String url = urls[i].trim();
            if (url.isEmpty()) {
                continue;
            }
            CountDownLatch connectedLatch = new CountDownLatch(1);
            ZooKeeper zk = new ZooKeeper(url, sessionTimeoutMs, event -> {
                if (event.getState() == Watcher.Event.KeeperState.SyncConnected) {
                    connectedLatch.countDown();
                }
            });

            if (!connectedLatch.await(sessionTimeoutMs, TimeUnit.MILLISECONDS)) {
                zk.close();
                throw new IOException("Timed out connecting to ZooKeeper at " + url);
            }
            long offset = (i + 1L) * OFFSET_STEP;
            log.info("ZooKeeper client {} connected to {} (node {}, offset {})", i + 1, url, COUNTER_PATHS[i], offset);
            nodes.add(new ZookeeperNode(COUNTER_PATHS[i], offset, zk));
        }

        if (nodes.isEmpty()) {
            throw new IllegalStateException("No ZooKeeper clients connected for URLs: " + zookeeperUrls);
        }
    }

    private void initializeZNodes() throws KeeperException, InterruptedException {
        for (ZookeeperNode node : nodes) {
            ensureZNodeExists(node.client(), "/counter", "0");
            ensureZNodeExists(node.client(), node.path(), "0");
        }
    }

    private void ensureZNodeExists(ZooKeeper client, String path, String initialData)
            throws KeeperException, InterruptedException {
        if (client.exists(path, false) != null) {
            return;
        }
        try {
            client.create(
                    path,
                    initialData.getBytes(StandardCharsets.UTF_8),
                    ZooDefs.Ids.OPEN_ACL_UNSAFE,
                    CreateMode.PERSISTENT
            );
        } catch (KeeperException.NodeExistsException ignored) {
            // Another instance created the node concurrently
        }
    }

    public List<ZookeeperNode> getConnectedNodes() {
        return nodes.stream()
                .filter(node -> node.client().getState() == ZooKeeper.States.CONNECTED)
                .toList();
    }

    @PreDestroy
    public void closeAll() {
        for (ZookeeperNode node : nodes) {
            try {
                node.client().close();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        nodes.clear();
        log.info("All ZooKeeper connections closed");
    }
}
