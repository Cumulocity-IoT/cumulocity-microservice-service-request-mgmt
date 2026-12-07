package cumulocity.microservice.service.request.mgmt.controller;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.cumulocity.sdk.client.SDKException;

import lombok.extern.slf4j.Slf4j;

/**
 * Translates errors returned by the Cumulocity platform APIs (wrapped by the Java SDK in {@link SDKException})
 * into a transparent {@link ErrorResponseBody}, instead of the generic Spring Boot 500 response which hides
 * the reason of the failure from the client.
 */
@Slf4j
@RestControllerAdvice
public class C8yExceptionHandler {

	public static final String ERROR_CODE_SOURCE_HIERARCHY_TOO_LARGE = "SOURCE_HIERARCHY_TOO_LARGE";
	public static final String ERROR_CODE_PLATFORM_PREFIX = "C8Y_";

	static final String MESSAGE_SOURCE_HIERARCHY_TOO_LARGE = "The selected asset has too many child assets and devices to load its service requests. "
			+ "Select an asset or group lower in the hierarchy, or exclude child assets (withSourceAssets=false) or child devices (withSourceDevices=false).";

	/** Message of the platform when a query (e.g. withSourceAssets / withSourceDevices on a large hierarchy) is too large. */
	private static final String PLATFORM_QUERY_TOO_LARGE = "exceeded max number of documents";

	/** The SDK formats the platform error as {error="...",message="...",info="...",details="..."}. */
	private static final Pattern PLATFORM_MESSAGE = Pattern.compile("message=\"([^\"]*)\"");

	@ExceptionHandler(SDKException.class)
	public ResponseEntity<ErrorResponseBody> handleSdkException(SDKException e) {
		String rawMessage = e.getMessage() != null ? e.getMessage() : "";

		if (rawMessage.contains(PLATFORM_QUERY_TOO_LARGE)) {
			log.warn("Platform query too large (http status {}): {}", e.getHttpStatus(), rawMessage);
			return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
					.body(new ErrorResponseBody(MESSAGE_SOURCE_HIERARCHY_TOO_LARGE, ERROR_CODE_SOURCE_HIERARCHY_TOO_LARGE));
		}

		HttpStatus status = resolveStatus(e.getHttpStatus());
		log.error("Platform request failed (http status {}): {}", e.getHttpStatus(), rawMessage, e);
		String errorCode = ERROR_CODE_PLATFORM_PREFIX + (e.getHttpStatus() > 0 ? e.getHttpStatus() : status.value());
		return ResponseEntity.status(status).body(new ErrorResponseBody(extractPlatformMessage(rawMessage), errorCode));
	}

	/**
	 * Client errors of the platform (4xx) are passed through, everything else is an internal server error.
	 */
	static HttpStatus resolveStatus(int platformStatus) {
		HttpStatus status = HttpStatus.resolve(platformStatus);
		if (status != null && status.is4xxClientError()) {
			return status;
		}
		return HttpStatus.INTERNAL_SERVER_ERROR;
	}

	/**
	 * Best effort extraction of the platform error message, falls back to a generic message.
	 */
	static String extractPlatformMessage(String rawMessage) {
		if (rawMessage != null) {
			Matcher matcher = PLATFORM_MESSAGE.matcher(rawMessage);
			if (matcher.find() && !matcher.group(1).isBlank()) {
				return "Cumulocity platform request failed: " + matcher.group(1);
			}
		}
		return "Cumulocity platform request failed!";
	}
}
