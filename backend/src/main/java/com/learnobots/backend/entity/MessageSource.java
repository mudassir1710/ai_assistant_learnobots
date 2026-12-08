package com.learnobots.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "message_source")
public class MessageSource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long messageId;

    @Column(nullable = false)
    private Long materialId;

    private Integer page;

    public Long getId() { return id; }
    public Long getMessageId() { return messageId; }
    public void setMessageId(Long messageId) { this.messageId = messageId; }
    public Long getMaterialId() { return materialId; }
    public void setMaterialId(Long materialId) { this.materialId = materialId; }
    public Integer getPage() { return page; }
    public void setPage(Integer page) { this.page = page; }
}