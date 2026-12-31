package com.froala.editor;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.file.Path;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;

/**
 * Minimal servlet request whose context serves files from a folder. Without a
 * folder it acts like a server that can't map paths to disk. Like Tomcat, it
 * reads repeated slashes as one.
 */
final class FakeRequest {

	private FakeRequest() {

	}

	static HttpServletRequest get(Path root) {
		return request(root, null, null, null);
	}

	static HttpServletRequest multipart(Path root, String fieldname, String filename, String mimeType, byte[] content) {
		Part part = proxy(Part.class, (method, args) -> {
			switch (method) {
			case "getHeader":
				return "form-data; name=\"" + fieldname + "\"; filename=\"" + filename + "\"";
			case "getContentType":
				return mimeType;
			case "getInputStream":
				return new ByteArrayInputStream(content);
			default:
				throw new UnsupportedOperationException(method);
			}
		});
		return request(root, "multipart/form-data; boundary=x", fieldname, part);
	}

	static HttpServletRequest request(Path root, String contentType, String fieldname, Part part) {
		ServletContext context = proxy(ServletContext.class, (method, args) -> {
			switch (method) {
			case "getRealPath":
				return root == null || args[0] == null ? null
						: root.resolve(((String) args[0]).replaceAll("/+", "/").substring(1)).toString();
			case "getMimeType":
				return ((String) args[0]).endsWith(".png") ? "image/png" : "text/plain";
			default:
				throw new UnsupportedOperationException(method);
			}
		});
		return proxy(HttpServletRequest.class, (method, args) -> {
			switch (method) {
			case "getContentType":
				return contentType;
			case "getPart":
				return args[0].equals(fieldname) ? part : null;
			case "getServletContext":
				return context;
			default:
				throw new UnsupportedOperationException(method);
			}
		});
	}

	private interface Handler {
		Object call(String method, Object[] args);
	}

	private static <T> T proxy(Class<T> type, Handler handler) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(self, method, args) -> handler.call(method.getName(), args)));
	}
}
