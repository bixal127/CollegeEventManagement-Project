package com.campusevents.repository;

import com.campusevents.domain.Registration;
import com.campusevents.domain.RegistrationStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RegistrationRepository extends JpaRepository<Registration, Long> {

    Optional<Registration> findByEventIdAndUserId(Long eventId, Long userId);

    @EntityGraph(attributePaths = {"event", "event.venue", "user"})
    Optional<Registration> findByQrToken(String qrToken);

    @EntityGraph(attributePaths = {"event", "event.venue", "user"})
    @Query("select r from Registration r where r.id = :id")
    Optional<Registration> findDetailedById(@Param("id") Long id);

    long countByEventIdAndStatusIn(Long eventId, Collection<RegistrationStatus> statuses);

    long countByEventIdAndStatus(Long eventId, RegistrationStatus status);

    /** Oldest waitlisted registration: the next person to get a seat. */
    Optional<Registration> findFirstByEventIdAndStatusOrderByRegisteredAtAscIdAsc(Long eventId, RegistrationStatus status);

    @EntityGraph(attributePaths = {"user"})
    List<Registration> findAllByEventIdAndStatusInOrderByStatusAscRegisteredAtAsc(
            Long eventId, Collection<RegistrationStatus> statuses);

    @Query("""
            select count(r) from Registration r
            where r.event.id = :eventId
              and r.status = com.campusevents.domain.RegistrationStatus.WAITLISTED
              and (r.registeredAt < :registeredAt or (r.registeredAt = :registeredAt and r.id < :id))
            """)
    long countWaitlistedAhead(@Param("eventId") Long eventId,
                              @Param("registeredAt") LocalDateTime registeredAt,
                              @Param("id") Long id);

    @Query("""
            select r from Registration r
            join fetch r.event e
            join fetch e.venue
            where r.user.id = :userId
            order by e.startTime desc
            """)
    List<Registration> findAllForUser(@Param("userId") Long userId);

    @Query("""
            select r from Registration r
            join fetch r.event e
            join fetch e.venue
            where r.user.id = :userId
              and r.status in :statuses
              and e.status = com.campusevents.domain.EventStatus.PUBLISHED
              and e.endTime > :now
            order by e.startTime asc
            """)
    List<Registration> findUpcomingForUser(@Param("userId") Long userId,
                                           @Param("statuses") Collection<RegistrationStatus> statuses,
                                           @Param("now") LocalDateTime now);

    /** Seats taken per event, for a list of events, as [eventId, count] rows. */
    @Query("""
            select r.event.id, count(r) from Registration r
            where r.event.id in :eventIds and r.status in :statuses
            group by r.event.id
            """)
    List<Object[]> countByEventIds(@Param("eventIds") Collection<Long> eventIds,
                                   @Param("statuses") Collection<RegistrationStatus> statuses);

    // ---------- reporting ----------

    long countByStatus(RegistrationStatus status);

    @Query("""
            select count(r) from Registration r
            where r.status in :statuses and r.event.endTime < :now
              and r.event.status = com.campusevents.domain.EventStatus.PUBLISHED
            """)
    long countForFinishedEvents(@Param("statuses") Collection<RegistrationStatus> statuses,
                                @Param("now") LocalDateTime now);

    @Query("""
            select e.category, count(r) from Registration r join r.event e
            where r.status in :statuses
            group by e.category
            """)
    List<Object[]> countByCategory(@Param("statuses") Collection<RegistrationStatus> statuses);

    @Query("""
            select e.id, e.title, e.capacity, count(r) from Registration r join r.event e
            where r.status in :statuses
            group by e.id, e.title, e.capacity
            order by count(r) desc
            """)
    List<Object[]> findMostPopularEvents(@Param("statuses") Collection<RegistrationStatus> statuses, Pageable pageable);
}
