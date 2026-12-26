package com.artech.portfolio.share.repository;

import com.artech.portfolio.share.entity.ShareImportRow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShareImportRowRepository extends JpaRepository<ShareImportRow, Long> {

    List<ShareImportRow> findByClientIdOrderBySortOrderAscIdAsc(Long clientId);

    Optional<ShareImportRow> findByIdAndClientId(Long id, Long clientId);
}
