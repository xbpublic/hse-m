package com.olderadmin;

import com.olderadmin.model.ActivityBooking;
import com.olderadmin.model.ActivityOccurrence;
import com.olderadmin.repository.ActivityBookingRepository;
import com.olderadmin.repository.ActivityOccurrenceRepository;
import com.olderadmin.service.ActivityBookingReconcileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class ActivityBookingReconcileServiceTest {

    @Autowired
    private ActivityBookingReconcileService activityBookingReconcileService;

    @Autowired
    private ActivityOccurrenceRepository activityOccurrenceRepository;

    @Autowired
    private ActivityBookingRepository activityBookingRepository;

    @Test
    @Transactional
    void reconcileSingleOccurrenceShouldFixCapacityBooked() {
        String unique = UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        ActivityOccurrence occurrence = new ActivityOccurrence();
        occurrence.setOccurrenceCode("REC" + unique);
        occurrence.setPlanId(900001L);
        occurrence.setTemplateId(900001L);
        occurrence.setTitle("对账测试场次" + unique);
        occurrence.setOccurrenceDate(LocalDateTime.now().plusDays(1).toLocalDate());
        occurrence.setStartTime(LocalDateTime.now().plusDays(1).withHour(9).withMinute(0).withSecond(0).withNano(0));
        occurrence.setEndTime(occurrence.getStartTime().plusHours(2));
        occurrence.setVenueId(900001L);
        occurrence.setVenueName("对账测试教室" + unique);
        occurrence.setCapacityTotal(20);
        occurrence.setCapacityBooked(9);
        occurrence.setBookingOpenTime(LocalDateTime.now().minusDays(1));
        occurrence.setBookingCloseTime(LocalDateTime.now().plusDays(1));
        occurrence.setCancelDeadlineTime(LocalDateTime.now().plusHours(12));
        occurrence.setOccurrenceStatus("PUBLISHED");
        occurrence = activityOccurrenceRepository.saveAndFlush(occurrence);

        ActivityBooking bookingA = new ActivityBooking();
        bookingA.setBookingNo("RB" + unique + "A");
        bookingA.setOccurrenceId(occurrence.getId());
        bookingA.setPlanId(occurrence.getPlanId());
        bookingA.setTemplateId(occurrence.getTemplateId());
        bookingA.setVenueId(occurrence.getVenueId());
        bookingA.setUserId(800001L);
        bookingA.setUserName("老干部甲");
        bookingA.setUserMobile("13900000001");
        bookingA.setOccurrenceTitle(occurrence.getTitle());
        bookingA.setVenueName(occurrence.getVenueName());
        bookingA.setOccurrenceStartTime(occurrence.getStartTime());
        bookingA.setOccurrenceEndTime(occurrence.getEndTime());
        bookingA.setSeatCount(1);
        bookingA.setBookingStatus("BOOKED");
        bookingA.setActiveBookingFlag(1);
        bookingA.setBookingSource("WECHAT");
        bookingA.setClientRequestId("reconcile-a-" + unique);
        bookingA.setBookedAt(LocalDateTime.now());

        ActivityBooking bookingB = new ActivityBooking();
        bookingB.setBookingNo("RB" + unique + "B");
        bookingB.setOccurrenceId(occurrence.getId());
        bookingB.setPlanId(occurrence.getPlanId());
        bookingB.setTemplateId(occurrence.getTemplateId());
        bookingB.setVenueId(occurrence.getVenueId());
        bookingB.setUserId(800002L);
        bookingB.setUserName("老干部乙");
        bookingB.setUserMobile("13900000002");
        bookingB.setOccurrenceTitle(occurrence.getTitle());
        bookingB.setVenueName(occurrence.getVenueName());
        bookingB.setOccurrenceStartTime(occurrence.getStartTime());
        bookingB.setOccurrenceEndTime(occurrence.getEndTime());
        bookingB.setSeatCount(2);
        bookingB.setBookingStatus("BOOKED");
        bookingB.setActiveBookingFlag(1);
        bookingB.setBookingSource("WECHAT");
        bookingB.setClientRequestId("reconcile-b-" + unique);
        bookingB.setBookedAt(LocalDateTime.now());

        activityBookingRepository.saveAndFlush(bookingA);
        activityBookingRepository.saveAndFlush(bookingB);

        activityBookingReconcileService.reconcileSingleOccurrence(occurrence.getId());

        ActivityOccurrence refreshed = activityOccurrenceRepository.findById(occurrence.getId()).orElseThrow();
        assertEquals(3, refreshed.getCapacityBooked());
        assertTrue("PUBLISHED".equals(refreshed.getOccurrenceStatus()) || "FULL".equals(refreshed.getOccurrenceStatus()));
    }
}
