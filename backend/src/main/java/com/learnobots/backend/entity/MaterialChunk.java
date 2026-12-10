package com.learnobots.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "material_chunk")
public class MaterialChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long courseId;

    @Column(nullable = false)
    private Long materialId;

    private Integer page;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String text;

    public Long getId() { return id; }
    public Long getCourseId() { return courseId; }
    public void setCourseId(Long courseId) { this.courseId = courseId; }
    public Long getMaterialId() { return materialId; }
    public void setMaterialId(Long materialId) { this.materialId = materialId; }
    public Integer getPage() { return page; }
    public void setPage(Integer page) { this.page = page; }
    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
}