package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.Drug;
import com.hospital.domain.DrugRequisition;
import com.hospital.domain.DrugRequisitionItem;
import com.hospital.domain.DrugStock;
import com.hospital.domain.StockMovement;
import com.hospital.domain.User;
import com.hospital.domain.enums.RequisitionStatus;
import com.hospital.domain.enums.StockMovementType;
import com.hospital.dto.ApproveRequest;
import com.hospital.dto.PurchaseInRequest;
import com.hospital.dto.RequisitionItemDto;
import com.hospital.dto.RequisitionRequest;
import com.hospital.dto.StockTakeRequest;
import com.hospital.repository.DrugRequisitionItemRepository;
import com.hospital.repository.DrugRequisitionRepository;
import com.hospital.repository.DrugRepository;
import com.hospital.repository.DrugStockRepository;
import com.hospital.repository.StockMovementRepository;
import com.hospital.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 药库管理服务：采购入库（批次）/ 库存与效期 / 药房请领（申请→审核→FIFO出库）/ 盘点。
 *
 * <p>批次库存 DrugStock 为药库库存；Drug.stock 为药房可发药库存，请领出库时由药库调入药房。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WarehouseService {

    private final DrugStockRepository stockRepository;
    private final StockMovementRepository movementRepository;
    private final DrugRequisitionRepository requisitionRepository;
    private final DrugRequisitionItemRepository itemRepository;
    private final DrugRepository drugRepository;
    private final UserRepository userRepository;

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int NEAR_EXPIRY_DAYS = 180;

    // ---------- 采购入库 ----------

    @Transactional
    public DrugStock purchaseIn(PurchaseInRequest req, Long operatorId) {
        Drug drug = drugRepository.findById(req.getDrugId())
                .orElseThrow(() -> new BusinessException(404, "药品不存在"));
        // 同药品同批号则累加数量
        Optional<DrugStock> existing = stockRepository.findByDrugIdOrderByExpiryDateAsc(drug.getId()).stream()
                .filter(s -> req.getBatchNo().equals(s.getBatchNo()))
                .findFirst();
        DrugStock stock;
        if (existing.isPresent()) {
            stock = existing.get();
            stock.setQuantity(stock.getQuantity() + req.getQuantity());
            if (req.getPurchasePrice() != null) stock.setPurchasePrice(req.getPurchasePrice());
            if (req.getRetailPrice() != null) stock.setRetailPrice(req.getRetailPrice());
            if (req.getSupplier() != null) stock.setSupplier(req.getSupplier());
        } else {
            stock = new DrugStock();
            stock.setStockNo(generateNo("STK"));
            stock.setDrugId(drug.getId());
            stock.setDrugCode(drug.getCode());
            stock.setDrugName(drug.getName());
            stock.setSpec(drug.getSpec());
            stock.setUnit(drug.getUnit());
            stock.setBatchNo(req.getBatchNo());
            stock.setProductionDate(req.getProductionDate());
            stock.setExpiryDate(req.getExpiryDate());
            stock.setQuantity(req.getQuantity());
            stock.setPurchasePrice(req.getPurchasePrice());
            stock.setRetailPrice(req.getRetailPrice() != null ? req.getRetailPrice() : drug.getPrice());
            stock.setSupplier(req.getSupplier());
            stock.setWarehouse("药库");
            stock.setLocation(req.getLocation());
        }
        stock = stockRepository.save(stock);

        // 记流水
        StockMovement m = new StockMovement();
        m.setMovementNo(generateNo("MOV"));
        m.setDrugId(drug.getId());
        m.setDrugCode(drug.getCode());
        m.setDrugName(drug.getName());
        m.setBatchNo(req.getBatchNo());
        m.setType(StockMovementType.PURCHASE_IN);
        m.setQuantity(req.getQuantity());
        m.setUnitPrice(req.getPurchasePrice());
        m.setAmount(req.getPurchasePrice() != null
                ? req.getPurchasePrice().multiply(BigDecimal.valueOf(req.getQuantity())) : null);
        m.setOperatorId(operatorId);
        m.setOperatorName(getUserName(operatorId));
        m.setCounterparty(req.getSupplier());
        m.setMovementTime(LocalDateTime.now());
        m.setNote(req.getNote());
        movementRepository.save(m);

        return fillFlags(stock);
    }

    // ---------- 库存查询 ----------

    @Transactional(readOnly = true)
    public List<DrugStock> listStock() {
        return stockRepository.findAllByOrderByDrugNameAsc().stream()
                .map(this::fillFlags).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<DrugStock> listNearExpiry() {
        LocalDate today = LocalDate.now();
        LocalDate threshold = today.plusDays(NEAR_EXPIRY_DAYS);
        return stockRepository.findAllByOrderByDrugNameAsc().stream()
                .filter(s -> s.getQuantity() > 0)
                .filter(s -> s.getExpiryDate() != null
                        && s.getExpiryDate().isAfter(today)
                        && s.getExpiryDate().isBefore(threshold))
                .map(this::fillFlags)
                .collect(Collectors.toList());
    }

    // ---------- 流水 ----------

    @Transactional(readOnly = true)
    public List<StockMovement> listMovements() {
        return movementRepository.findAllByOrderByMovementTimeDesc();
    }

    @Transactional(readOnly = true)
    public List<StockMovement> listMovementsByDrug(Long drugId) {
        return movementRepository.findByDrugIdOrderByMovementTimeDesc(drugId);
    }

    // ---------- 药房请领 ----------

    @Transactional
    public DrugRequisition requisition(RequisitionRequest req, Long applicantId) {
        DrugRequisition r = new DrugRequisition();
        r.setRequisitionNo(generateNo("REQ"));
        r.setRequestDeptId(req.getRequestDeptId());
        r.setRequestDeptName(req.getRequestDeptName());
        r.setApplicantId(applicantId);
        r.setApplicantName(req.getApplicantName() != null ? req.getApplicantName() : getUserName(applicantId));
        r.setStatus(RequisitionStatus.REQUESTED);
        r.setNote(req.getNote());
        r = requisitionRepository.save(r);

        List<DrugRequisitionItem> items = new ArrayList<>();
        for (RequisitionItemDto dto : req.getItems()) {
            Drug drug = drugRepository.findById(dto.getDrugId())
                    .orElseThrow(() -> new BusinessException(404, "药品不存在：" + dto.getDrugId()));
            DrugRequisitionItem item = new DrugRequisitionItem();
            item.setRequisitionId(r.getId());
            item.setDrugId(drug.getId());
            item.setDrugCode(drug.getCode());
            item.setDrugName(drug.getName());
            item.setSpec(drug.getSpec());
            item.setUnit(drug.getUnit());
            item.setQuantity(dto.getQuantity());
            items.add(itemRepository.save(item));
        }
        r.setItems(items);
        return r;
    }

    @Transactional(readOnly = true)
    public List<DrugRequisition> listRequisitions() {
        return requisitionRepository.findAllByOrderByApplyTimeDesc().stream()
                .map(this::fillItems).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public DrugRequisition getRequisition(Long id) {
        DrugRequisition r = requisitionRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "请领单不存在"));
        return fillItems(r);
    }

    @Transactional
    public DrugRequisition approve(ApproveRequest req) {
        DrugRequisition r = requisitionRepository.findById(req.getRequisitionId())
                .orElseThrow(() -> new BusinessException(404, "请领单不存在"));
        if (r.getStatus() != RequisitionStatus.REQUESTED) {
            throw new BusinessException("请领单非待审核状态");
        }
        if (Boolean.FALSE.equals(req.getApproved())) {
            r.setStatus(RequisitionStatus.REJECTED);
            r.setAuditTime(LocalDateTime.now());
            r.setAuditorName(req.getAuditorName());
            return requisitionRepository.save(r);
        }
        List<DrugRequisitionItem> items = itemRepository.findByRequisitionId(r.getId());
        for (RequisitionItemDto dto : req.getItems()) {
            items.stream().filter(i -> i.getId().equals(dto.getItemId())).findFirst().ifPresent(i -> {
                i.setApprovedQuantity(dto.getApprovedQuantity());
                itemRepository.save(i);
            });
        }
        r.setStatus(RequisitionStatus.APPROVED);
        r.setAuditTime(LocalDateTime.now());
        r.setAuditorName(req.getAuditorName());
        return requisitionRepository.save(r);
    }

    /** 出库：按审核数量 FIFO 扣减批次库存，增加药房库存，记流水。 */
    @Transactional
    public DrugRequisition issue(Long requisitionId, Long operatorId) {
        DrugRequisition r = requisitionRepository.findById(requisitionId)
                .orElseThrow(() -> new BusinessException(404, "请领单不存在"));
        if (r.getStatus() != RequisitionStatus.APPROVED) {
            throw new BusinessException("请领单非已审核状态，不可出库");
        }
        List<DrugRequisitionItem> items = itemRepository.findByRequisitionId(r.getId());
        String operatorName = getUserName(operatorId);
        for (DrugRequisitionItem item : items) {
            int need = item.getApprovedQuantity() != null ? item.getApprovedQuantity() : item.getQuantity();
            // FIFO：按效期升序扣减
            List<DrugStock> batches = stockRepository.findByDrugIdOrderByExpiryDateAsc(item.getDrugId()).stream()
                    .filter(s -> s.getQuantity() > 0).collect(Collectors.toList());
            int remaining = need;
            StringBuilder batchUsed = new StringBuilder();
            for (DrugStock s : batches) {
                if (remaining <= 0) break;
                int take = Math.min(s.getQuantity(), remaining);
                s.setQuantity(s.getQuantity() - take);
                stockRepository.save(s);
                if (batchUsed.length() > 0) batchUsed.append(",");
                batchUsed.append(s.getBatchNo());
                remaining -= take;
            }
            if (remaining > 0) {
                throw new BusinessException("药品「" + item.getDrugName() + "」库存不足，缺 " + remaining);
            }
            item.setIssuedQuantity(need);
            item.setBatchNo(batchUsed.toString());
            itemRepository.save(item);

            // 药房库存增加
            drugRepository.findById(item.getDrugId()).ifPresent(d -> {
                d.setStock(d.getStock() + need);
                drugRepository.save(d);
            });

            // 记流水
            StockMovement m = new StockMovement();
            m.setMovementNo(generateNo("MOV"));
            m.setDrugId(item.getDrugId());
            m.setDrugCode(item.getDrugCode());
            m.setDrugName(item.getDrugName());
            m.setBatchNo(batchUsed.toString());
            m.setType(StockMovementType.REQUISITION_OUT);
            m.setQuantity(need);
            m.setOperatorId(operatorId);
            m.setOperatorName(operatorName);
            m.setCounterparty(r.getRequestDeptName());
            m.setRequisitionId(r.getId());
            m.setMovementTime(LocalDateTime.now());
            movementRepository.save(m);
        }
        r.setStatus(RequisitionStatus.ISSUED);
        r.setIssueTime(LocalDateTime.now());
        return requisitionRepository.save(r);
    }

    // ---------- 盘点 ----------

    @Transactional
    public StockMovement stockTake(StockTakeRequest req, Long operatorId) {
        DrugStock s = stockRepository.findById(req.getStockId())
                .orElseThrow(() -> new BusinessException(404, "库存批次不存在"));
        int diff = req.getActualQuantity() - s.getQuantity();
        StockMovement m = new StockMovement();
        m.setMovementNo(generateNo("MOV"));
        m.setDrugId(s.getDrugId());
        m.setDrugCode(s.getDrugCode());
        m.setDrugName(s.getDrugName());
        m.setBatchNo(s.getBatchNo());
        m.setType(diff >= 0 ? StockMovementType.STOCK_TAKE_PROFIT : StockMovementType.STOCK_TAKE_LOSS);
        m.setQuantity(Math.abs(diff));
        m.setOperatorId(operatorId);
        m.setOperatorName(getUserName(operatorId));
        m.setMovementTime(LocalDateTime.now());
        m.setNote("账面" + s.getQuantity() + "，实盘" + req.getActualQuantity()
                + (req.getNote() != null ? "；" + req.getNote() : ""));
        s.setQuantity(req.getActualQuantity());
        stockRepository.save(s);
        return movementRepository.save(m);
    }

    // ---------- 药品目录（供入库/请领选药） ----------

    @Transactional(readOnly = true)
    public List<Drug> listDrugs() {
        return drugRepository.findAll();
    }

    // ---------- 工具 ----------

    private DrugStock fillFlags(DrugStock s) {
        LocalDate today = LocalDate.now();
        s.setExpired(s.getExpiryDate() != null && s.getExpiryDate().isBefore(today));
        s.setNearExpiry(!Boolean.TRUE.equals(s.getExpired())
                && s.getExpiryDate() != null
                && s.getExpiryDate().isAfter(today)
                && s.getExpiryDate().isBefore(today.plusDays(NEAR_EXPIRY_DAYS)));
        return s;
    }

    private DrugRequisition fillItems(DrugRequisition r) {
        r.setItems(itemRepository.findByRequisitionId(r.getId()));
        return r;
    }

    private String getUserName(Long userId) {
        if (userId == null) return null;
        return userRepository.findById(userId).map(User::getName).orElse(null);
    }

    private String generateNo(String prefix) {
        return prefix + LocalDateTime.now().format(NO_FMT)
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }
}
