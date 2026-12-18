package com.campusevents.repository;

import com.campusevents.domain.Event;
import com.campusevents.domain.EventCategory;
import com.campusevents.domain.EventStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long> {

    /**
     * Loads the event with a row lock (SELECT ... FOR UPDATE) so that concurrent
     * registrations for the same event are serialised and seats are never oversold.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"venue", "createdBy"})
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findDetailedById(@Param("id") Long id);

    /** Events at the same venue whose time range overlaps [start, end). */
    @Query("""
            select e from Event e
            where e.venue.id = :venueId
              and e.status in :statuses
              and (:excludeId is null or e.id <> :excludeId)
              and e.startTime < :end
              and e.endTime > :start
            order by e.startTime
            """)
    List<Event> findClashes(@Param("venueId") Long venueId,
                            @Param("start") LocalDateTime start,
                            @Param("end") LocalDateTime end,
                            @Param("excludeId") Long excludeId,
                            @Param("statuses") Collection<EventStatus> statuses);

    /** Published events that have not finished yet, with optional keyword and category filters. */
    @EntityGraph(attributePaths = {"venue"})
    @Query("""
            select e from Event e
            where e.status = com.campusevents.domain.EventStatus.PUBLISHED
              and e.endTime > :now
              and (:category is null or e.category = :category)
              and (cast(:q as string) is null
                   or lower(e.title) like lower(concat('%', cast(:q as string), '%'))
                   or lower(e.description) like lower(concat('%', cast(:q as string), '%')))
            """)
    Page<Event> searchUpcoming(@Param("q") String query,
                               @Param("category") EventCategory category,
                               @Param("now") LocalDateTime now,
                               Pageable pageable);

    @EntityGraph(attributePaths = {"venue"})
    @Query("""
            select e from Event e
            where e.status = com.campusevents.domain.EventStatus.PUBLISHED
              and e.endTime <= :now
              and (:category is null or e.category = :category)
              and (cast(:q as string) is null
                   or lower(e.title) like lower(concat('%', cast(:q as string), '%'))
                   or lower(e.description) like lower(concat('%', cast(:q as string), '%')))
            """)
    Page<Event> searchPast(@Param("q") String query,
                           @Param("category") EventCategory category,
                           @Param("now") LocalDateTime now,
                           Pageable pageable);

    @EntityGraph(attributePaths = {"venue", "createdBy"})
    List<Event> findAllByStatusOrderByStartTimeAsc(EventStatus status);

    @EntityGraph(attributePaths = {"venue"})
    List<Event> findAllByCreatedByIdOrderByStartTimeDesc(Long userId);

    @EntityGraph(attributePaths = {"venue"})
    List<Event> findAllByStatusAndStartTimeBeforeAndEndTimeAfterOrderByStartTimeAsc(
            EventStatus status, LocalDateTime rangeEnd, LocalDateTime rangeStart);

    @EntityGraph(attributePaths = {"venue"})
    List<Event> findTop5ByStatusAndEndTimeAfterOrderByStartTimeAsc(EventStatus status, LocalDateTime now);

    /** Published events starting within the reminder window that have not been reminded yet. */
    List<Event> findAllByStatusAndReminderSentFalseAndStartTimeBetween(
            EventStatus status, LocalDateTime from, LocalDateTime to);

    long countByStatus(EventStatus status);

    @Query("select e.startTime from Event e where e.status = :status and e.startTime >= :from")
    List<LocalDateTime> findStartTimesSince(@Param("status") EventStatus status, @Param("from") LocalDateTime from);
}
