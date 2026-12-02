package com.zhou.internhelper.entity;

import jakarta.persistence.*;

/**
 * 岗位工作地点（多 base）。
 *
 * <p>一个岗位可能有多个工作地点（如「北京/上海/合肥」），job 表只保留首段，
 * 其余 base 落在本表；筛选时通过 EXISTS 关联本表，使第二、第三个城市也能命中岗位。</p>
 */
@Entity
@Table(name = "job_location",
        indexes = {
                @Index(name = "idx_jl_job", columnList = "job_id"),
                @Index(name = "idx_jl_region", columnList = "province,city,district"),
                @Index(name = "idx_jl_city", columnList = "city")
        })
public class JobLocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 所属岗位 id */
    @Column(name = "job_id", nullable = false)
    private Long jobId;

    @Column(length = 32)
    private String province;

    @Column(length = 32)
    private String city;

    @Column(length = 64)
    private String district;

    /** base 顺序，0 为首个（与 job 表主地点一致） */
    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 0;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getJobId() { return jobId; }
    public void setJobId(Long jobId) { this.jobId = jobId; }
    public String getProvince() { return province; }
    public void setProvince(String province) { this.province = province; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getDistrict() { return district; }
    public void setDistrict(String district) { this.district = district; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
