package com.zhou.internhelper.repository;

import com.zhou.internhelper.entity.JobLocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface JobLocationRepository extends JpaRepository<JobLocation, Long> {

    /** 重建某岗位的全部 base 时先清空旧行 */
    @Modifying
    @Query("delete from JobLocation l where l.jobId = :jobId")
    void deleteByJobId(@Param("jobId") Long jobId);

    List<JobLocation> findByJobIdOrderBySortOrderAsc(Long jobId);

    /** 城市筛选：走 idx_jl_city */
    @Query("select distinct l.jobId from JobLocation l where l.city = :city")
    List<Long> findJobIdsByCity(@Param("city") String city);
}
