package com.freightpay.common.pagination;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import lombok.Value;

@Value
public class CursorConnection<T> {
  List<CursorEdge<T>> edges;
  PageInfo pageInfo;

  public static <T> CursorConnection<T> from(
      List<T> fetchedNodes, int requestedSize, Function<T, UUID> idExtractor) {
    boolean hasNextPage = fetchedNodes.size() > requestedSize;
    List<T> pageNodes =
        hasNextPage ? fetchedNodes.subList(0, requestedSize) : List.copyOf(fetchedNodes);
    List<CursorEdge<T>> edges =
        pageNodes.stream()
            .map(node -> new CursorEdge<>(CursorCodec.encode(idExtractor.apply(node)), node))
            .toList();
    String endCursor = edges.isEmpty() ? null : edges.getLast().getCursor();
    return new CursorConnection<>(edges, new PageInfo(hasNextPage, endCursor));
  }
}
