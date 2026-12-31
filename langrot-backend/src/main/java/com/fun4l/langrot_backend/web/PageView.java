package com.fun4l.langrot_backend.web;

import java.util.List;

import org.springframework.data.domain.Page;

/** One page of a list. The first page is 0. */
public record PageView<T>(List<T> items, int page, int totalPages, long totalItems) {

	public static <T> PageView<T> of(Page<T> page) {
		return new PageView<>(page.getContent(), page.getNumber(), page.getTotalPages(), page.getTotalElements());
	}

}
