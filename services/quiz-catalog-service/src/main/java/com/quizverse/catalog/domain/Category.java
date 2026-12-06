package com.quizverse.catalog.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/** Category tree node; parentId == null means top-level category, otherwise a sub-category. */
@Document("categories")
public class Category {

    @Id
    private String id;          // slug, e.g. "bilim" or "fizik"
    private String name;
    @Indexed
    private String parentId;
    private String icon;
    private int sortOrder;

    public Category() {
    }

    public Category(String id, String name, String parentId, String icon, int sortOrder) {
        this.id = id;
        this.name = name;
        this.parentId = parentId;
        this.icon = icon;
        this.sortOrder = sortOrder;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getParentId() { return parentId; }
    public void setParentId(String parentId) { this.parentId = parentId; }
    public String getIcon() { return icon; }
    public void setIcon(String icon) { this.icon = icon; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
