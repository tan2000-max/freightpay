package com.freightpay.common.idgen.impl;

import com.freightpay.common.idgen.IdGenerator;
import java.net.NetworkInterface;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Enumeration;

/** 64-bit IDs: sign bit, 41-bit millisecond timestamp, 10-bit node, 12-bit sequence. */
public class SnowflakeIdGenerator implements IdGenerator<Long> {

  private static final int NODE_ID_BITS = 10;
  private static final int SEQUENCE_BITS = 12;
  private static final long MAX_NODE_ID = (1L << NODE_ID_BITS) - 1;
  private static final long MAX_SEQUENCE = (1L << SEQUENCE_BITS) - 1;
  private static final long CUSTOM_EPOCH = 1420070400000L;

  private final long nodeId;
  private long lastTimestamp = -1;
  private long sequence;

  public SnowflakeIdGenerator() {
    this.nodeId = createNodeId();
  }

  SnowflakeIdGenerator(long nodeId) {
    if (nodeId < 0 || nodeId > MAX_NODE_ID) {
      throw new IllegalArgumentException("Snowflake node ID must be between 0 and 1023");
    }
    this.nodeId = nodeId;
  }

  @Override
  public synchronized Long newId() {
    long timestamp = Instant.now().toEpochMilli() - CUSTOM_EPOCH;
    if (timestamp < lastTimestamp) {
      throw new IllegalStateException("System clock moved backwards");
    }
    if (timestamp == lastTimestamp) {
      sequence = (sequence + 1) & MAX_SEQUENCE;
      if (sequence == 0) {
        while (timestamp <= lastTimestamp) {
          Thread.onSpinWait();
          timestamp = Instant.now().toEpochMilli() - CUSTOM_EPOCH;
        }
      }
    } else {
      sequence = 0;
    }
    lastTimestamp = timestamp;
    return timestamp << (NODE_ID_BITS + SEQUENCE_BITS) | nodeId << SEQUENCE_BITS | sequence;
  }

  private long createNodeId() {
    try {
      StringBuilder hardwareAddress = new StringBuilder();
      Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
      while (interfaces.hasMoreElements()) {
        byte[] address = interfaces.nextElement().getHardwareAddress();
        if (address != null) {
          for (byte value : address) {
            hardwareAddress.append(String.format("%02X", value));
          }
        }
      }
      return hardwareAddress.toString().hashCode() & MAX_NODE_ID;
    } catch (Exception exception) {
      return new SecureRandom().nextInt() & MAX_NODE_ID;
    }
  }
}
