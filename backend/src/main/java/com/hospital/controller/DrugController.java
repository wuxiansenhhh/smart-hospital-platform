package com.hospital.controller;

import com.hospital.common.ApiResponse;
import com.hospital.domain.Drug;
import com.hospital.repository.DrugRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 药品字典接口。
 */
@Tag(name = "药品字典", description = "药品查询")
@RestController
@RequestMapping("/api/drugs")
@RequiredArgsConstructor
public class DrugController {

    private final DrugRepository drugRepository;

    @GetMapping
    public ApiResponse<List<Drug>> list(@RequestParam(required = false) String keyword) {
        if (keyword != null && !keyword.trim().isEmpty()) {
            return ApiResponse.ok(drugRepository.findByNameContainingAndStatus(keyword.trim(), 1));
        }
        return ApiResponse.ok(drugRepository.findByStatus(1));
    }

    @GetMapping("/{id}")
    public ApiResponse<Drug> get(@PathVariable Long id) {
        return ApiResponse.ok(drugRepository.findById(id).orElse(null));
    }
}
