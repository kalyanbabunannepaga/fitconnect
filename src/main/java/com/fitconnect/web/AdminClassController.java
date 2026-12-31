package com.fitconnect.web;

import com.fitconnect.booking.ClassScheduleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;

/** The admin's changes to the timetable. Everything under /api/admin needs the ADMIN role (see SecurityConfig). */
@RestController
@RequestMapping("/api/admin/slots")
public class AdminClassController {

    /** A new class. */
    public record NewSlot(@NotBlank @Size(max = 80) String title, @NotBlank @Size(max = 80) String trainer,
                          @NotNull @Future OffsetDateTime startsAt, @Min(1) @Max(200) int capacity) {
    }

    /** A new number of seats. */
    public record Capacity(@Min(1) @Max(200) int capacity) {
    }

    private final ClassScheduleService schedule;

    public AdminClassController(ClassScheduleService schedule) {
        this.schedule = schedule;
    }

    /** Adds a class. */
    @PostMapping
    public void add(@Valid @RequestBody NewSlot slot) {
        schedule.add(slot.title(), slot.trainer(), slot.startsAt(), slot.capacity());
    }

    /** Changes the number of seats, but never below what is booked. */
    @PutMapping("/{id}")
    public void setCapacity(@PathVariable long id, @Valid @RequestBody Capacity body) {
        schedule.setCapacity(id, body.capacity());
    }

    /** Cancels a class with all its bookings. */
    @DeleteMapping("/{id}")
    public void cancel(@PathVariable long id) {
        schedule.cancel(id);
    }
}
