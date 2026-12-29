package com.example.linkup.repo;

import com.example.linkup.model.ChatConnection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConnectionRepository extends JpaRepository<ChatConnection, UUID> {

    @Query("select c from ChatConnection c where (c.requesterId = :a and c.receiverId = :b) "
            + "or (c.requesterId = :b and c.receiverId = :a)")
    Optional<ChatConnection> findBetween(@Param("a") UUID a, @Param("b") UUID b);

    List<ChatConnection> findByReceiverIdAndStatus(UUID receiverId, ChatConnection.Status status);

    List<ChatConnection> findByRequesterIdAndStatus(UUID requesterId, ChatConnection.Status status);

    List<ChatConnection> findByStatusAndBlockedBy(ChatConnection.Status status, UUID blockedBy);

    @Query("select c from ChatConnection c where (c.requesterId = :u or c.receiverId = :u) and c.status = :s")
    List<ChatConnection> findForUser(@Param("u") UUID u, @Param("s") ChatConnection.Status s);
}
