package com.assu.server.domain.partnership.entity;

import com.assu.server.domain.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
@Builder
@AllArgsConstructor
public class PaperContent extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "paper_id")
    private Paper paper;

    @Column(name = "benefit_condition", length = 255)
    private String benefitCondition;

    @Column(name = "benefit", columnDefinition = "TEXT")
    private String benefit;

    @Column(name = "caution", length = 255)
    private String caution;

    @Column(name = "min_people")
    private Integer minPeople;

    public String toDisplayText() {
        String text =
                benefitCondition == null || benefitCondition.isBlank() ? benefit : benefitCondition + " " + benefit;
        return caution == null || caution.isBlank() ? text : text + " (" + caution + ")";
    }
}
