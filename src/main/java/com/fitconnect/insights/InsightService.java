package com.fitconnect.insights;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;

/** Reads how full each kind of class is. It changes nothing. */
@Service
public class InsightService {

    /** The slot that could be added: an hour after the fullest one, with the same coach and seats. */
    public record NewSlot(String title, String trainer, OffsetDateTime startsAt, int capacity) {
    }

    /** One kind of class over the coming days. Suggestion is set only when a slot should be added. */
    public record ClassDemand(String title, int classes, int booked, int seats, int waiting, Advice advice,
                              NewSlot suggestion) {
    }

    private record Row(String title, int classes, int booked, int seats, int waiting) {
    }

    private final JdbcClient db;

    InsightService(JdbcClient db) {
        this.db = db;
    }

    /** Demand for the next 7 days, fullest first. */
    public List<ClassDemand> demand() {
        return db.sql("""
                        select s.title, count(*)::int as classes, sum(s.booked)::int as booked,
                               sum(s.capacity)::int as seats,
                               coalesce(sum((select count(*) from waitlist w where w.session_id = s.id)), 0)::int
                                   as waiting
                        from class_session s
                        where not s.demo and not s.cancelled
                          and s.starts_at > now() and s.starts_at < now() + interval '7 days'
                        group by s.title
                        order by 5 desc, sum(s.booked)::float / sum(s.capacity) desc, s.title""")
                .query(Row.class).list().stream().map(this::judge).toList();
    }

    private ClassDemand judge(Row row) {
        Advice advice = Advice.of((double) row.booked() / row.seats(), row.waiting());
        NewSlot suggestion = advice == Advice.ADD_SLOT ? after(row.title()) : null;
        return new ClassDemand(row.title(), row.classes(), row.booked(), row.seats(), row.waiting(), advice,
                suggestion);
    }

    /** Null if every candidate time already has this class. */
    private NewSlot after(String title) {
        return db.sql("""
                        select s.title, s.trainer, s.starts_at + interval '1 hour' as starts_at, s.capacity
                        from class_session s
                        where s.title = ? and not s.demo and not s.cancelled
                          and s.starts_at > now() and s.starts_at < now() + interval '7 days'
                          and not exists (select 1 from class_session t where t.title = s.title and not t.demo
                                          and t.starts_at = s.starts_at + interval '1 hour')
                        order by (select count(*) from waitlist w where w.session_id = s.id) desc,
                                 s.booked::float / s.capacity desc, s.starts_at
                        limit 1""")
                .param(title).query(NewSlot.class).optional().orElse(null);
    }
}
