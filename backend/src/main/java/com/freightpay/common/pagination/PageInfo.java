package com.freightpay.common.pagination;

import lombok.Value;

@Value
public class PageInfo {
  boolean hasNextPage;
  String endCursor;
}
