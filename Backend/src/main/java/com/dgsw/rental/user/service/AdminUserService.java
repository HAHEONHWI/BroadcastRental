package com.dgsw.rental.user.service;

import com.dgsw.rental.common.dto.PageResponse;
import com.dgsw.rental.common.error.ApiException;
import com.dgsw.rental.common.error.ErrorCode;
import com.dgsw.rental.user.domain.User;
import com.dgsw.rental.user.domain.UserStatus;
import com.dgsw.rental.user.dto.AdminUserResponse;
import com.dgsw.rental.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminUserService {

	private final UserRepository userRepository;

	/** 먼저 가입한 순서. 승인 대기 목록은 먼저 신청한 사람부터 처리한다 */
	public PageResponse<AdminUserResponse> list(UserStatus status, int page, int size) {
		PageRequest pageable = PageRequest.of(page, size, Sort.by("createdAt", "id"));
		Page<User> users = status == null ? userRepository.findAll(pageable) : userRepository.findByStatus(status, pageable);
		return PageResponse.of(users, AdminUserResponse::from);
	}

	@Transactional
	public AdminUserResponse approve(Long id) {
		User user = find(id);
		user.approve();
		return AdminUserResponse.from(user);
	}

	@Transactional
	public AdminUserResponse reject(Long id) {
		User user = find(id);
		user.reject();
		return AdminUserResponse.from(user);
	}

	private User find(Long id) {
		return userRepository.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "사용자를 찾을 수 없습니다."));
	}
}
