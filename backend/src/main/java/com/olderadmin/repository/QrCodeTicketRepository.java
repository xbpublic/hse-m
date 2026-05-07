package com.olderadmin.repository;

import com.olderadmin.model.QrCodeTicket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface QrCodeTicketRepository extends JpaRepository<QrCodeTicket, Long> {

    Optional<QrCodeTicket> findByTicketNo(String ticketNo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<QrCodeTicket> findWithLockByTicketNo(String ticketNo);

    List<QrCodeTicket> findByBookingIdAndCodeTypeAndTicketStatusOrderByIdDesc(Long bookingId,
                                                                              String codeType,
                                                                              String ticketStatus);

    List<QrCodeTicket> findByUserIdAndCodeTypeAndTicketStatusOrderByIdDesc(Long userId,
                                                                            String codeType,
                                                                            String ticketStatus);

    List<QrCodeTicket> findByBookingIdInAndCodeTypeAndTicketStatus(Collection<Long> bookingIds,
                                                                   String codeType,
                                                                   String ticketStatus);
}
