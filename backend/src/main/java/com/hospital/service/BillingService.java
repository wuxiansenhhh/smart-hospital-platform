package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.ChargeItem;
import com.hospital.domain.Payment;
import com.hospital.domain.enums.ChargeStatus;
import com.hospital.domain.enums.PayChannel;
import com.hospital.repository.ChargeItemRepository;
import com.hospital.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 收费结算服务：按患者聚合未缴费用 → 一次支付一张发票。
 */
@Service
@RequiredArgsConstructor
public class BillingService {

    private final ChargeItemRepository chargeItemRepository;
    private final PaymentRepository paymentRepository;

    @Transactional(readOnly = true)
    public List<ChargeItem> listUnpaidByPatient(Long patientId) {
        return chargeItemRepository.findByPatientIdAndStatusOrderByCreatedAtAsc(patientId, ChargeStatus.UNPAID);
    }

    @Transactional(readOnly = true)
    public List<ChargeItem> listByVisit(Long visitId) {
        return chargeItemRepository.findByVisitIdOrderByCreatedAtAsc(visitId);
    }

    /**
     * 收费：将患者全部未缴项置为已缴并生成发票。
     *
     * @return 支付记录（含发票号）
     */
    @Transactional
    public Payment payByPatient(Long patientId, PayChannel channel, Long cashierId) {
        List<ChargeItem> unpaid = listUnpaidByPatient(patientId);
        if (unpaid.isEmpty()) {
            throw new BusinessException("该患者没有待缴费用");
        }
        BigDecimal total = unpaid.stream()
                .map(ChargeItem::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        LocalDateTime now = LocalDateTime.now();
        for (ChargeItem item : unpaid) {
            item.setStatus(ChargeStatus.PAID);
            item.setPaidAt(now);
            chargeItemRepository.save(item);
        }

        Payment payment = new Payment();
        payment.setInvoiceNo("FP" + now.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS")));
        payment.setPatientId(patientId);
        payment.setVisitId(unpaid.get(0).getVisitId());
        payment.setAmount(total);
        payment.setChannel(channel);
        payment.setCashierId(cashierId);
        payment.setPaidAt(now);
        paymentRepository.save(payment);
        return payment;
    }

    /**
     * 收费日报：今日总额、笔数、渠道分布。
     */
    @Transactional(readOnly = true)
    public Map<String, Object> dailyReport(LocalDate date) {
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        List<Payment> payments = paymentRepository.findByPaidAtBetween(start, end);

        BigDecimal total = payments.stream()
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, BigDecimal> byChannel = payments.stream()
                .collect(Collectors.groupingBy(p -> p.getChannel().name(),
                        LinkedHashMap::new,
                        Collectors.reducing(BigDecimal.ZERO, Payment::getAmount, BigDecimal::add)));

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("date", date.toString());
        report.put("total", total);
        report.put("count", payments.size());
        report.put("byChannel", byChannel);
        report.put("payments", payments);
        return report;
    }
}
