package com.example.campusmarket.conversation;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface MessageRepository extends JpaRepository<Message, Long> {
    List<Message> findByConversationIdAndIdGreaterThanOrderByIdAsc(UUID conversationId, long after, Limit limit);

    List<Message> findByConversationIdAndIdLessThanOrderByIdDesc(UUID conversationId, long before, Limit limit);

    @Query("select m from Message m where m.id in "
            + "(select max(n.id) from Message n where n.conversationId in :conversationIds group by n.conversationId)")
    List<Message> findLatestIn(Collection<UUID> conversationIds);
}
