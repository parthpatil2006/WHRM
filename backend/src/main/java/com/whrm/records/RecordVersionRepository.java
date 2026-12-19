package com.whrm.records;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Spring Data repository for immutable RecordVersion snapshots. */
@Repository
public interface RecordVersionRepository extends JpaRepository<RecordVersion, UUID> {

    /** List all versions of a health record ordered oldest to newest. */
    @Query("SELECT v FROM RecordVersion v JOIN FETCH v.changedBy "
            + "WHERE v.record.id = :recordId ORDER BY v.versionNumber ASC")
    List<RecordVersion> findByRecordIdOrderByVersionNumberAsc(@Param("recordId") UUID recordId);
}
