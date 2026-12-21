package com.froala.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

import com.froala.editor.s3.S3Config;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

class S3Test {

	private static final String SECRET = "test-secret";

	private static S3Config config(String region) {
		S3Config config = new S3Config();
		config.bucket = "test-bucket";
		config.region = region;
		config.keyStart = "uploads/";
		config.acl = "public-read";
		config.accessKey = "TESTACCESSKEY";
		config.secretKey = SECRET;
		return config;
	}

	private static byte[] hmac(byte[] key, String data) throws Exception {
		Mac mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(key, "HmacSHA256"));
		return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void signsThePolicyWithSignatureVersion4() throws Exception {
		Map<Object, Object> hash = S3.getHash(config("eu-west-1"));
		Map<?, ?> params = (Map<?, ?>) hash.get("params");

		String[] scope = ((String) params.get("x-amz-credential")).split("/");
		assertEquals("TESTACCESSKEY", scope[0]);
		assertEquals("eu-west-1", scope[2]);
		assertEquals(scope[1] + "T000000Z", params.get("x-amz-date"));

		byte[] key = hmac(("AWS4" + SECRET).getBytes(StandardCharsets.UTF_8), scope[1]);
		for (String part : new String[] { "eu-west-1", "s3", "aws4_request" }) {
			key = hmac(key, part);
		}
		assertEquals(HexFormat.of().formatHex(hmac(key, (String) params.get("policy"))),
				params.get("x-amz-signature"));
	}

	@Test
	void describesTheUploadInThePolicy() throws Exception {
		Map<Object, Object> hash = S3.getHash(config("eu-west-1"));
		Map<?, ?> params = (Map<?, ?>) hash.get("params");

		JsonObject policy = JsonParser.parseString(
				new String(Base64.getDecoder().decode((String) params.get("policy")), StandardCharsets.UTF_8))
				.getAsJsonObject();

		String conditions = policy.get("conditions").toString();
		assertTrue(conditions.contains("{\"bucket\":\"test-bucket\"}"));
		assertTrue(conditions.contains("{\"acl\":\"public-read\"}"));
		assertTrue(conditions.contains("[\"starts-with\",\"$key\",\"uploads/\"]"));
		assertTrue(policy.get("expiration").getAsString().matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\.000Z"));
	}

	@Test
	void returnsTheBucketRegionAndKeyStart() throws Exception {
		Map<Object, Object> hash = S3.getHash(config("eu-west-1"));

		assertEquals("test-bucket", hash.get("bucket"));
		assertEquals("s3-eu-west-1", hash.get("region"));
		assertEquals("uploads/", hash.get("keyStart"));
	}

	@Test
	void usesTheDefaultRegionWhenNoneIsSet() throws Exception {
		assertEquals("s3", S3.getHash(config(null)).get("region"));
	}
}
