package com.example.linkup.repo;

import com.example.linkup.model.MessageEntity;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MessageRepository extends JpaRepository<MessageEntity, UUID> {

    /** Messages sent TO this user. ">=" plus client-side de-duplication means nothing is missed at equal timestamps. */
    @Query("select m from MessageEntity m where m.connectionId in :ids and m.senderId <> :me "
            + "and m.serverTime >= :since order by m.serverTime asc")
    List<MessageEntity> sync(@Param("ids") Collection<UUID> ids, @Param("me") UUID me,
                             @Param("since") long since, Pageable page);

    List<MessageEntity> findBySenderIdAndDeliveredAtGreaterThan(UUID senderId, Long since);
}
