package com.dgsw.rental.user.domain;

import com.dgsw.rental.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 부서 트리. 하위 부서가 있으면 가입 때 하위 부서와 세부 직위를 받는다 */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Department extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "parent_id")
	private Department parent;

	@Column(nullable = false, length = 50)
	private String name;

	@Column(nullable = false)
	private int sortOrder;

	@Column(nullable = false)
	private boolean urgentRentalAllowed;

	@OneToMany(mappedBy = "parent")
	@OrderBy("sortOrder, id")
	private List<Department> children = new ArrayList<>();

	/** 화면 표시용 이름. 예: "방송부 2학년부" */
	public String fullName() {
		return parent == null ? name : parent.getName() + " " + name;
	}
}
