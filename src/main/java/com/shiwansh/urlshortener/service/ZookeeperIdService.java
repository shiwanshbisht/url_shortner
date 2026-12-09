package com.shiwansh.urlshortener.service;

import com.shiwansh.urlshortener.config.ZookeeperConfig;
import com.shiwansh.urlshortener.config.ZookeeperConfig.ZookeeperNode;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.data.Stat;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Generates globally unique sequential IDs using ZooKeeper counter znodes.
 */
@Service
public class ZookeeperIdService {

    private static final long MAX_SEQUENCE = 999_999L;

    private final ZookeeperConfig zookeeperConfig;

    public ZookeeperIdService(ZookeeperConfig zookeeperConfig) {
        this.zookeeperConfig = zookeeperConfig;
    }

    public long generateUniqueId() {
        List<ZookeeperNode> connectedNodes = new ArrayList<>(zookeeperConfig.getConnectedNodes());
        if (connectedNodes.isEmpty()) {
            throw new IllegalStateException("No connected ZooKeeper nodes available");
        }

        Collections.shuffle(connectedNodes);
        for (ZookeeperNode node : connectedNodes) {
            try {
                return getAndIncrement(node);
            } catch (Exception ignored) {
                // Fall back to another connected ZooKeeper node on version conflict or node failure
            }
        }

        throw new IllegalStateException("All ZooKeeper nodes failed to generate a unique ID");
    }

    private long getAndIncrement(ZookeeperNode node) throws KeeperException, InterruptedException {
        Stat stat = new Stat();
        byte[] data = node.client().getData(node.path(), false, stat);
        long current = 0L;
        if (data != null && data.length > 0) {
            try {
                current = Long.parseLong(new String(data, StandardCharsets.UTF_8).trim());
            } catch (NumberFormatException ignored) {
                current = 0L;
            }
        }

        if (current > MAX_SEQUENCE) {
            throw new IllegalStateException("Sequence overflow on " + node.path());
        }

        long next = current + 1L;
        node.client().setData(
                node.path(),
                String.valueOf(next).getBytes(StandardCharsets.UTF_8),
                stat.getVersion()
        );

        return node.offset() + next;
    }
}

