package io.github.kevin.shellforge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * 卡片-知识点关联实体，对应数据库表 {@code card_knowledge_point}。
 */
@Getter
@Setter
@TableName("card_knowledge_point")
public class CardKnowledgePoint {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("card_id")
    private Long cardId;

    @TableField("knowledge_point_id")
    private Long knowledgePointId;
}
