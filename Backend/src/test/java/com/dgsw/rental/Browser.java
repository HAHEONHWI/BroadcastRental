package com.dgsw.rental;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** 브라우저처럼 쿠키(SESSION, XSRF-TOKEN)를 들고 다니고, CSRF 토큰을 X-XSRF-TOKEN 헤더로 돌려보내는 테스트 클라이언트 */
public final class Browser {

	private final TestRestTemplate rest;
	private final Map<String, String> cookies = new LinkedHashMap<>();

	public Browser(TestRestTemplate rest) {
		this.rest = rest;
	}

	/** 아무 GET 요청으로 XSRF-TOKEN 쿠키를 먼저 받아 둔다 (프론트가 첫 화면을 여는 것과 같다) */
	public Browser open() {
		get("/api/departments");
		return this;
	}

	public ResponseEntity<String> get(String path) {
		return send(HttpMethod.GET, path, null);
	}

	public ResponseEntity<String> post(String path, Object body) {
		return send(HttpMethod.POST, path, body);
	}

	public ResponseEntity<String> put(String path) {
		return send(HttpMethod.PUT, path, null);
	}

	public ResponseEntity<String> put(String path, Object body) {
		return send(HttpMethod.PUT, path, body);
	}

	public ResponseEntity<String> patch(String path, Object body) {
		return send(HttpMethod.PATCH, path, body);
	}

	public ResponseEntity<String> delete(String path) {
		return send(HttpMethod.DELETE, path, null);
	}

	public ResponseEntity<String> patch(String path) {
		return send(HttpMethod.PATCH, path, null);
	}

	/** multipart 파일 하나를 part 이름으로 올린다 */
	public ResponseEntity<String> upload(String path, String part, byte[] content, String filename, MediaType type) {
		HttpHeaders fileHeaders = new HttpHeaders();
		fileHeaders.setContentType(type);
		fileHeaders.setContentDispositionFormData(part, filename);
		MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
		body.add(part, new HttpEntity<>(content, fileHeaders));
		return send(HttpMethod.POST, path, body, MediaType.MULTIPART_FORM_DATA);
	}

	public String cookie(String name) {
		return cookies.get(name);
	}

	private ResponseEntity<String> send(HttpMethod method, String path, Object body) {
		return send(method, path, body, MediaType.APPLICATION_JSON);
	}

	private ResponseEntity<String> send(HttpMethod method, String path, Object body, MediaType contentType) {
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(contentType);
		if (!cookies.isEmpty()) {
			headers.add(HttpHeaders.COOKIE, cookies.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining("; ")));
		}
		if (cookies.containsKey("XSRF-TOKEN")) {
			headers.add("X-XSRF-TOKEN", cookies.get("XSRF-TOKEN"));
		}
		ResponseEntity<String> res = rest.exchange(path, method, new HttpEntity<>(body, headers), String.class);
		for (String setCookie : res.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE)) {
			String pair = setCookie.split(";", 2)[0];
			String name = pair.substring(0, pair.indexOf('='));
			String value = pair.substring(pair.indexOf('=') + 1);
			if (value.isEmpty() || setCookie.contains("Max-Age=0")) {
				cookies.remove(name);
			} else {
				cookies.put(name, value);
			}
		}
		return res;
	}
}
