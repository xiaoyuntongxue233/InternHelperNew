package com.zhou.internhelper.dto;

import com.zhou.internhelper.entity.CandidateProfile;
import jakarta.validation.constraints.Size;

/**
 * P2-2 批 1：个人资料保存的边界 DTO。
 * 只做长度校验；月份/天数/字数的收敛（clamp）仍由 Controller/Service 既有逻辑负责，
 * 避免把 UI 允许的「先填越界值再自动收敛」行为改坏。
 */
public class ProfilePatchRequest {

    @Size(max = 255)
    private String name;
    @Size(max = 255)
    private String schoolFull;
    @Size(max = 255)
    private String schoolShort;
    @Size(max = 255)
    private String major;
    @Size(max = 255)
    private String grade;
    @Size(max = 255)
    private String degree;
    @Size(max = 255)
    private String skills;
    @Size(max = 2000)
    private String evidence;
    private Integer minMonths;
    private Integer maxMonths;
    private Integer daysPerWeek;
    @Size(max = 255)
    private String startFrom;
    private Boolean aiAgentOk;
    @Size(max = 255)
    private String style;
    private Integer minLen;
    private Integer maxLen;

    /** 旧调用（含单测）以实体作为 patch，转成 DTO 后复用同一条保存路径 */
    public static ProfilePatchRequest from(CandidateProfile p) {
        ProfilePatchRequest d = new ProfilePatchRequest();
        d.name = p.getName();
        d.schoolFull = p.getSchoolFull();
        d.schoolShort = p.getSchoolShort();
        d.major = p.getMajor();
        d.grade = p.getGrade();
        d.degree = p.getDegree();
        d.skills = p.getSkills();
        d.evidence = p.getEvidence();
        d.minMonths = p.getMinMonths();
        d.maxMonths = p.getMaxMonths();
        d.daysPerWeek = p.getDaysPerWeek();
        d.startFrom = p.getStartFrom();
        d.aiAgentOk = p.getAiAgentOk();
        d.style = p.getStyle();
        d.minLen = p.getMinLen();
        d.maxLen = p.getMaxLen();
        return d;
    }

    public void applyTo(CandidateProfile p) {
        if (name != null) p.setName(name);
        if (schoolFull != null) p.setSchoolFull(schoolFull);
        if (schoolShort != null) p.setSchoolShort(schoolShort);
        if (major != null) p.setMajor(major);
        if (grade != null) p.setGrade(grade);
        if (degree != null) p.setDegree(degree);
        if (skills != null) p.setSkills(skills);
        if (evidence != null) p.setEvidence(evidence);
        if (minMonths != null) p.setMinMonths(minMonths);
        if (maxMonths != null) p.setMaxMonths(maxMonths);
        if (daysPerWeek != null) p.setDaysPerWeek(daysPerWeek);
        if (startFrom != null) p.setStartFrom(startFrom);
        if (aiAgentOk != null) p.setAiAgentOk(aiAgentOk);
        if (style != null) p.setStyle(style);
        if (minLen != null) p.setMinLen(minLen);
        if (maxLen != null) p.setMaxLen(maxLen);
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSchoolFull() { return schoolFull; }
    public void setSchoolFull(String schoolFull) { this.schoolFull = schoolFull; }
    public String getSchoolShort() { return schoolShort; }
    public void setSchoolShort(String schoolShort) { this.schoolShort = schoolShort; }
    public String getMajor() { return major; }
    public void setMajor(String major) { this.major = major; }
    public String getGrade() { return grade; }
    public void setGrade(String grade) { this.grade = grade; }
    public String getDegree() { return degree; }
    public void setDegree(String degree) { this.degree = degree; }
    public String getSkills() { return skills; }
    public void setSkills(String skills) { this.skills = skills; }
    public String getEvidence() { return evidence; }
    public void setEvidence(String evidence) { this.evidence = evidence; }
    public Integer getMinMonths() { return minMonths; }
    public void setMinMonths(Integer minMonths) { this.minMonths = minMonths; }
    public Integer getMaxMonths() { return maxMonths; }
    public void setMaxMonths(Integer maxMonths) { this.maxMonths = maxMonths; }
    public Integer getDaysPerWeek() { return daysPerWeek; }
    public void setDaysPerWeek(Integer daysPerWeek) { this.daysPerWeek = daysPerWeek; }
    public String getStartFrom() { return startFrom; }
    public void setStartFrom(String startFrom) { this.startFrom = startFrom; }
    public Boolean getAiAgentOk() { return aiAgentOk; }
    public void setAiAgentOk(Boolean aiAgentOk) { this.aiAgentOk = aiAgentOk; }
    public String getStyle() { return style; }
    public void setStyle(String style) { this.style = style; }
    public Integer getMinLen() { return minLen; }
    public void setMinLen(Integer minLen) { this.minLen = minLen; }
    public Integer getMaxLen() { return maxLen; }
    public void setMaxLen(Integer maxLen) { this.maxLen = maxLen; }
}
