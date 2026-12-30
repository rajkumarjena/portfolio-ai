package com.artech.portfolio.mf.repository;

import com.artech.portfolio.mf.entity.MfFolioScheme;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/** Accepted scheme holdings (MF.md 7c). */
public interface MfFolioSchemeRepository extends JpaRepository<MfFolioScheme, Long> {

    @Query("select s from MfFolioScheme s join fetch s.folioReference where s.clientId = :clientId")
    List<MfFolioScheme> findByClientId(@Param("clientId") Long clientId);

    @Query("select s from MfFolioScheme s join fetch s.folioReference where s.folioId in :folioIds")
    List<MfFolioScheme> findByFolioIdIn(@Param("folioIds") Collection<Long> folioIds);

    List<MfFolioScheme> findByFolioId(Long folioId);

    @Query("select s from MfFolioScheme s join fetch s.folioReference where s.folioId in :folioIds order by s.scheme")
    List<MfFolioScheme> findByFolioIdInOrderByScheme(@Param("folioIds") Collection<Long> folioIds);

    @Modifying
    @Transactional
    @Query("delete from MfFolioScheme s where s.clientId = :clientId")
    int deleteByClientId(@Param("clientId") Long clientId);
}
