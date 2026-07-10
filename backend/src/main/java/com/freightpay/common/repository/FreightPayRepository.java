package com.freightpay.common.repository;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.StreamSupport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

/** Base repository for entities isolated by Hibernate's {@code @TenantId} discriminator. */
@NoRepositoryBean
public interface FreightPayRepository<T, ID> extends JpaRepository<T, ID> {

  @Override
  default Optional<T> findById(ID id) {
    return findAllById(Collections.singleton(id)).stream().findFirst();
  }

  @Override
  default void deleteById(ID id) {
    deleteAllByIdInBatch(Collections.singleton(id));
  }

  @Override
  default void deleteAllById(Iterable<? extends ID> ids) {
    List<ID> idList = StreamSupport.stream(ids.spliterator(), false).map(id -> (ID) id).toList();
    deleteAllByIdInBatch(idList);
  }
}
