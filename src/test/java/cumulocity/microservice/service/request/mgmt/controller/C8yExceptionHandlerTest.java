package cumulocity.microservice.service.request.mgmt.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.cumulocity.sdk.client.SDKException;

class C8yExceptionHandlerTest {

	private final C8yExceptionHandler handler = new C8yExceptionHandler();

	private static String platformError(int status, String error, String message) {
		return "Http status code: " + status + "\n{error=\"" + error + "\",message=\"" + message
				+ "\",info=\"https://cumulocity.com/guides/reference/rest-implementation\",details=\"null\"}";
	}

	@Test
	void queryTooLargeIsMappedTo422WithHint() {
		SDKException e = new SDKException(500, platformError(500, "general/internalError",
				"The query exceeded max number of documents that can be extracted into memory"));

		ResponseEntity<ErrorResponseBody> response = handler.handleSdkException(e);

		assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, response.getStatusCode());
		assertEquals(C8yExceptionHandler.ERROR_CODE_SOURCE_HIERARCHY_TOO_LARGE, response.getBody().getErrorCode());
		assertEquals(C8yExceptionHandler.MESSAGE_SOURCE_HIERARCHY_TOO_LARGE, response.getBody().getMessage());
	}

	@Test
	void otherServerErrorReturnsPlatformMessage() {
		SDKException e = new SDKException(503, platformError(503, "general/serviceUnavailable", "Service unavailable"));

		ResponseEntity<ErrorResponseBody> response = handler.handleSdkException(e);

		assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
		assertEquals("C8Y_503", response.getBody().getErrorCode());
		assertEquals("Cumulocity platform request failed: Service unavailable", response.getBody().getMessage());
	}

	@Test
	void clientErrorIsPassedThrough() {
		SDKException e = new SDKException(403, platformError(403, "security/Forbidden", "Access is denied"));

		ResponseEntity<ErrorResponseBody> response = handler.handleSdkException(e);

		assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
		assertEquals("C8Y_403", response.getBody().getErrorCode());
		assertEquals("Cumulocity platform request failed: Access is denied", response.getBody().getMessage());
	}

	@Test
	void exceptionWithoutStatusAndParsableMessage() {
		SDKException e = new SDKException("Connection refused");

		ResponseEntity<ErrorResponseBody> response = handler.handleSdkException(e);

		assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
		assertEquals("C8Y_500", response.getBody().getErrorCode());
		assertEquals("Cumulocity platform request failed!", response.getBody().getMessage());
	}
}
