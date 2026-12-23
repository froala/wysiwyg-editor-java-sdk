package com.froala.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.TimeZone;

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

	private static JsonObject policy(Map<Object, Object> hash) {
		Map<?, ?> params = (Map<?, ?>) hash.get("params");
		return JsonParser.parseString(
				new String(Base64.getDecoder().decode((String) params.get("policy")), StandardCharsets.UTF_8))
				.getAsJsonObject();
	}

	@Test
	void describesTheUploadInThePolicy() throws Exception {
		JsonObject policy = policy(S3.getHash(config("eu-west-1")));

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

	@Test
	void usesTheDefaultRegionWhenItIsReadAtRunTime() throws Exception {
		// A region from the environment is never the same object as a constant.
		for (String region : new String[] { new String("us-east-1"), new String("s3") }) {
			Map<Object, Object> hash = S3.getHash(config(region));
			Map<?, ?> params = (Map<?, ?>) hash.get("params");

			assertEquals("s3", hash.get("region"));
			assertEquals("us-east-1", ((String) params.get("x-amz-credential")).split("/")[2]);
		}
	}

	@Test
	void usesUtcInEveryTimeZone() throws Exception {
		TimeZone original = TimeZone.getDefault();
		try {
			// At any moment, the local date differs from the UTC date in one of the last two.
			for (String zone : new String[] { "America/Chicago", "Asia/Kolkata", "Etc/GMT+12", "Etc/GMT-14" }) {
				TimeZone.setDefault(TimeZone.getTimeZone(zone));

				LocalDate before = LocalDate.now(ZoneOffset.UTC);
				Map<Object, Object> hash = S3.getHash(config("eu-west-1"));
				LocalDate after = LocalDate.now(ZoneOffset.UTC);

				Duration left = Duration.between(Instant.now(),
						Instant.parse(policy(hash).get("expiration").getAsString()));
				assertTrue(left.toSeconds() > 4 * 60 && left.toSeconds() <= 5 * 60, zone + ": " + left);

				LocalDate signed = LocalDate.parse(
						((String) ((Map<?, ?>) hash.get("params")).get("x-amz-date")).substring(0, 8),
						DateTimeFormatter.BASIC_ISO_DATE);
				assertTrue(signed.equals(before) || signed.equals(after), zone + ": " + signed);
			}
		} finally {
			TimeZone.setDefault(original);
		}
	}
}
