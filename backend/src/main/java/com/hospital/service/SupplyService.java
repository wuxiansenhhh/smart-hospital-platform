package com.hospital.service;

import com.hospital.common.BusinessException;
import com.hospital.domain.Supply;
import com.hospital.domain.SupplyInventory;
import com.hospital.domain.SupplyRequisition;
import com.hospital.domain.SupplyRequisitionItem;
import com.hospital.domain.enums.RequisitionStatus;
import com.hospital.dto.SupplyInboundRequest;
import com.hospital.dto.SupplyRequisitionRequest;
import com.hospital.repository.SupplyInventoryRepository;
import com.hospital.repository.SupplyRequisitionRepository;
import com.hospital.repository.SupplyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 物资耗材 SPD 服务：字典维护 / 采购入库 / 科室申领 / 库存预警。
 */
@Service
@RequiredArgsConstructor
public class SupplyService {

    private final SupplyRepository supplyRepository;
    private final SupplyInventoryRepository inventoryRepository;
    private final SupplyRequisitionRepository requisitionRepository;

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    // ---------- 耗材字典 ----------

    @Transactional(readOnly = true)
    public List<Supply> list() {
        return supplyRepository.findByStatusOrderByIdAsc(1);
    }

    @Transactional
    public Supply save(Supply supply) {
        if (supply.getCode() == null || supply.getCode().trim().isEmpty()) {
            supply.setCode("SP" + System.currentTimeMillis() + ThreadLocalRandom.current().nextInt(100));
        }
        return supplyRepository.save(supply);
    }

    @Transactional(readOnly = true)
    public Supply get(Long id) {
        return supplyRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "耗材不存在"));
    }

    // ---------- 入库 ----------

    /** 采购入库（创建/更新批次库存）。 */
    @Transactional
    public SupplyInventory inbound(SupplyInboundRequest req) {
        Supply supply = supplyRepository.findById(req.getSupplyId())
                .orElseThrow(() -> new BusinessException(404, "耗材不存在"));

        SupplyInventory inv;
        if (req.getBatchNo() != null && !req.getBatchNo().trim().isEmpty()) {
            inv = inventoryRepository.findBySupplyIdAndBatchNo(req.getSupplyId(), req.getBatchNo())
                    .orElseGet(SupplyInventory::new);
        } else {
            inv = new SupplyInventory();
            inv.setBatchNo(genBatchNo());
        }
        inv.setSupplyId(supply.getId());
        inv.setSupplyName(supply.getName());
        if (req.getQuantity() == null || req.getQuantity() <= 0) {
            throw new BusinessException("入库数量必须大于 0");
        }
        int addQty = inv.getQuantity() == null ? 0 : inv.getQuantity();
        inv.setQuantity(addQty + req.getQuantity());
        inv.setTotalIn((inv.getTotalIn() == null ? 0 : inv.getTotalIn()) + req.getQuantity());
        inv.setInboundNo(req.getInboundNo() == null ? genInboundNo() : req.getInboundNo());
        if (req.getExpiryDate() != null) inv.setExpiryDate(req.getExpiryDate());
        return inventoryRepository.save(inv);
    }

    /** 某耗材总库存（汇总所有批次）。 */
    @Transactional(readOnly = true)
    public int totalStock(Long supplyId) {
        return inventoryRepository.totalStockBySupplyId(supplyId);
    }

    @Transactional(readOnly = true)
    public List<SupplyInventory> listInventory(Long supplyId) {
        return supplyId != null
                ? inventoryRepository.findAvailableBySupplyId(supplyId)
                : inventoryRepository.findAll();
    }

    /** 库存预警：低于最小库存的耗材列表。 */
    @Transactional(readOnly = true)
    public List<Supply> lowStock() {
        return inventoryRepository.findLowStockSupplies();
    }

    // ---------- 科室申领 ----------

    @Transactional
    public SupplyRequisition createRequisition(SupplyRequisitionRequest req, Long applicantId) {
        SupplyRequisition r = new SupplyRequisition();
        r.setReqNo("SR" + LocalDateTime.now().format(NO_FMT)
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000)));
        r.setDeptId(req.getDeptId());
        r.setDeptName(req.getDeptName());
        r.setApplicantId(applicantId);
        r.setApplicantName(req.getApplicantName());
        r.setPurpose(req.getPurpose());
        r.setNote(req.getNote());
        r.setStatus(RequisitionStatus.REQUESTED);

        BigDecimal total = BigDecimal.ZERO;
        if (req.getItems() != null) {
            for (SupplyRequisitionRequest.Item i : req.getItems()) {
                Supply supply = supplyRepository.findById(i.getSupplyId())
                        .orElseThrow(() -> new BusinessException(404, "耗材不存在"));
                SupplyRequisitionItem item = new SupplyRequisitionItem();
                item.setRequisitionId(null); // 先保存再关联
                item.setSupplyId(supply.getId());
                item.setSupplyName(supply.getName());
                item.setSupplySpec(supply.getSpec());
                item.setUnit(supply.getUnit());
                item.setQuantity(i.getQuantity());
                item.setUnitPrice(supply.getPrice());
                BigDecimal amt = supply.getPrice() != null
                        ? supply.getPrice().multiply(BigDecimal.valueOf(i.getQuantity()))
                        : BigDecimal.ZERO;
                item.setAmount(amt);
                total = total.add(amt);
                r.getItems().add(item);
            }
        }
        r.setAmount(total);
        SupplyRequisition saved = requisitionRepository.save(r);
        // 回填 items.requisitionId（因为 mappedBy=requisition，需要 item.requisition 对象，不是 id）
        for (SupplyRequisitionItem item : saved.getItems()) {
            item.setRequisitionId(saved.getId());
        }
        return saved;
    }

    /** 审批申领。 */
    @Transactional
    public SupplyRequisition approveRequisition(Long id, Long approverId) {
        SupplyRequisition r = requisitionRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "申领单不存在"));
        if (r.getStatus() != RequisitionStatus.REQUESTED) {
            throw new BusinessException("当前状态不可审批");
        }
        r.setStatus(RequisitionStatus.APPROVED);
        r.setApprovedBy(approverId);
        r.setApprovedTime(LocalDateTime.now());
        return requisitionRepository.save(r);
    }

    /** 驳回申领。 */
    @Transactional
    public SupplyRequisition rejectRequisition(Long id, String reason) {
        SupplyRequisition r = requisitionRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "申领单不存在"));
        if (r.getStatus() != RequisitionStatus.REQUESTED) {
            throw new BusinessException("当前状态不可驳回");
        }
        r.setStatus(RequisitionStatus.REJECTED);
        r.setNote(reason);
        return requisitionRepository.save(r);
    }

    /** 出库（扣减库存）。 */
    @Transactional
    public SupplyRequisition issueRequisition(Long id) {
        SupplyRequisition r = requisitionRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "申领单不存在"));
        if (r.getStatus() != RequisitionStatus.APPROVED) {
            throw new BusinessException("未审批的申领单不可出库");
        }
        // 扣减批次库存（按先进先出）
        for (SupplyRequisitionItem item : r.getItems()) {
            int need = item.getQuantity();
            List<SupplyInventory> batches = inventoryRepository.findAvailableBySupplyId(item.getSupplyId());
            for (SupplyInventory batch : batches) {
                if (need <= 0) break;
                int take = Math.min(batch.getQuantity(), need);
                batch.setQuantity(batch.getQuantity() - take);
                inventoryRepository.save(batch);
                need -= take;
            }
            if (need > 0) {
                throw new BusinessException("耗材库存不足，无法出库：" + item.getSupplyName());
            }
        }
        r.setStatus(RequisitionStatus.ISSUED);
        return requisitionRepository.save(r);
    }

    @Transactional(readOnly = true)
    public List<SupplyRequisition> listRequisitions() {
        return requisitionRepository.findAllByOrderByCreatedAtDesc();
    }

    // ---------- 工具 ----------

    private String genBatchNo() {
        return "B" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    private String genInboundNo() {
        return "IN" + LocalDateTime.now().format(NO_FMT)
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }
}
