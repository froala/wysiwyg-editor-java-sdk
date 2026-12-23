package com.froala.editor;

import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import jakarta.servlet.http.Part;

/**
 * Basic utils.
 * 
 * @author florin@froala.com
 *
 */
public final class Utils {

	/**
	 * Private constructor.
	 */
	private Utils() {

	}

	private static final SecureRandom random = new SecureRandom();

	/**
	 * A random name for an uploaded file: 40 hex characters, the same shape as
	 * before, so two uploads never get the same name.
	 *
	 * @return Random hex string.
	 * @throws NoSuchAlgorithmException
	 *             Never; kept so existing callers still compile.
	 */
	public static String generateUniqueString() throws NoSuchAlgorithmException {
		byte[] bytes = new byte[20];
		random.nextBytes(bytes);
		return bytesToHex(bytes);
	}

	public static String bytesToHex(byte[] in) {
		StringBuilder builder = new StringBuilder();
		for (byte b : in) {
			builder.append(String.format("%02x", b));
		}
		return builder.toString();
	}

	public static String getFileName(Part part) {
		for (String cd : part.getHeader("content-disposition").split(";")) {
			if (cd.trim().startsWith("filename")) {
				return cd.substring(cd.indexOf('=') + 1).trim().replace("\"", "");
			}
		}
		return null;
	}

	public static byte[] hmac(byte[] key, String data) throws Exception {
		Mac sha256_HMAC = Mac.getInstance("HmacSHA256");
		SecretKeySpec secret_key = new SecretKeySpec(key, "HmacSHA256");
		sha256_HMAC.init(secret_key);

		return sha256_HMAC.doFinal(data.getBytes("UTF-8"));
	}

	public static String hmac_hex(byte[] key, String data) throws Exception {
		return HexFormat.of().formatHex(hmac(key, data));
	}
	
	public static String join(String delimiter, String[] elements) {
	    String res = "";
	    
	    for(int i = 0; i < elements.length; i++) {
	        if(i > 0) {
	            res += delimiter;
	        }
	        res += elements[i];
	    }
	    
	    return res;
	}
}
