package com.campusevents.repository;

import com.campusevents.domain.Feedback;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FeedbackRepository extends JpaRepository<Feedback, Long> {

    boolean existsByEventIdAndUserId(Long eventId, Long userId);

    @EntityGraph(attributePaths = {"user"})
    List<Feedback> findAllByEventIdOrderByCreatedAtDesc(Long eventId);

    @Query("select avg(f.rating) from Feedback f where f.event.id = :eventId")
    Double averageRating(@Param("eventId") Long eventId);

    @Query("select avg(f.rating) from Feedback f")
    Double overallAverageRating();

    @Query("""
            select e.id, e.title, avg(f.rating), count(f) from Feedback f join f.event e
            group by e.id, e.title
            order by avg(f.rating) desc, count(f) desc
            """)
    List<Object[]> findTopRatedEvents(Pageable pageable);
}
