package com.freightpay.common.command;

@FunctionalInterface
public interface Command<T> {

  T execute();
}
