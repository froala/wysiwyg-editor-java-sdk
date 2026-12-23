package com.froala.examples.servlets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.webresources.DirResourceSet;
import org.apache.catalina.webresources.StandardRoot;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Runs the example servlets on Tomcat and calls them over HTTP like the editor does.
 */
class ExamplesTest {

	@TempDir
	static Path temp;

	private static Tomcat tomcat;
	private static Path webapp;
	private static final HttpClient client = HttpClient.newHttpClient();

	@BeforeAll
	static void startTomcat() throws Exception {
		webapp = Files.createDirectories(temp.resolve("webapp"));
		Path webInf = Files.createDirectories(webapp.resolve("WEB-INF"));
		Files.copy(Path.of("WebContent/WEB-INF/web.xml"), webInf.resolve("web.xml"));
		Files.copy(Path.of("WebContent/index.html"), webapp.resolve("index.html"));

		tomcat = new Tomcat();
		tomcat.setBaseDir(temp.resolve("tomcat").toString());
		tomcat.setPort(0);
		Context context = tomcat.addWebapp("", webapp.toString());
		StandardRoot resources = new StandardRoot(context);
		resources.addPreResources(new DirResourceSet(resources, "/WEB-INF/classes",
				new File("target/classes").getAbsolutePath(), "/"));
		context.setResources(resources);
		tomcat.getConnector().setProperty("address", "localhost");
		tomcat.start();
	}

	@AfterAll
	static void stopTomcat() throws Exception {
		tomcat.stop();
		tomcat.destroy();
	}

	private static URI uri(String path) {
		return URI.create("http://localhost:" + tomcat.getConnector().getLocalPort() + path);
	}

	private static HttpResponse<String> get(String path) throws Exception {
		return client.send(HttpRequest.newBuilder(uri(path)).build(), BodyHandlers.ofString());
	}

	private static JsonObject upload(String path, String fieldname, String filename, String mimeType, byte[] content)
			throws Exception {
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		body.write(("--x\r\nContent-Disposition: form-data; name=\"" + fieldname + "\"; filename=\"" + filename
				+ "\"\r\nContent-Type: " + mimeType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
		body.write(content);
		body.write("\r\n--x--\r\n".getBytes(StandardCharsets.UTF_8));

		HttpResponse<String> response = client.send(
				HttpRequest.newBuilder(uri(path)).header("Content-Type", "multipart/form-data; boundary=x")
						.POST(BodyPublishers.ofByteArray(body.toByteArray())).build(),
				BodyHandlers.ofString());
		assertEquals(200, response.statusCode(), response.body());
		return JsonParser.parseString(response.body()).getAsJsonObject();
	}

	private static void delete(String path, String link) throws Exception {
		HttpResponse<String> response = post(path, "src=" + URLEncoder.encode(link, StandardCharsets.UTF_8));
		assertEquals(200, response.statusCode());
		assertFalse(Files.exists(file(link)));
	}

	private static HttpResponse<String> post(String path, String form) throws Exception {
		return client.send(HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/x-www-form-urlencoded")
				.POST(BodyPublishers.ofString(form)).build(), BodyHandlers.ofString());
	}

	private static void assertServed(String link) throws Exception {
		assertEquals(200, get(link).statusCode(), link);
	}

	private static Path file(String link) {
		return webapp.resolve(link.substring(1));
	}

	private static String link(JsonObject response) {
		assertTrue(response.has("link"), response.toString());
		return response.get("link").getAsString();
	}

	private static byte[] png(int width, int height) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", out);
		return out.toByteArray();
	}

	@Test
	void servesTheExamplePage() throws Exception {
		assertEquals(200, get("/").statusCode());
	}

	@Test
	void uploadsListsAndDeletesAnImage() throws Exception {
		byte[] content = png(20, 10);
		String link = link(upload("/upload_image", "file", "photo.png", "image/png", content));
		assertServed(link);
		assertArrayEquals(content, Files.readAllBytes(file(link)));

		boolean listed = false;
		for (JsonElement image : JsonParser.parseString(get("/load_images").body()).getAsJsonArray()) {
			listed |= image.getAsJsonObject().get("url").getAsString().equals(link);
		}
		assertTrue(listed);

		delete("/delete_image", link);
	}

	@Test
	void uploadsAndDeletesAFile() throws Exception {
		byte[] content = "hello".getBytes(StandardCharsets.UTF_8);
		String link = link(upload("/upload_file", "file", "notes.txt", "text/plain", content));
		assertServed(link);
		assertArrayEquals(content, Files.readAllBytes(file(link)));
		delete("/delete_file", link);
	}

	@Test
	void uploadsAndDeletesAVideo() throws Exception {
		byte[] content = { 1, 2, 3 };
		String link = link(upload("/upload_video", "file", "clip.mp4", "video/mp4", content));
		assertServed(link);
		assertArrayEquals(content, Files.readAllBytes(file(link)));
		delete("/delete_video", link);
	}

	@Test
	void deletesOnlyUploads() throws Exception {
		for (String path : new String[] { "/delete_image", "/delete_file", "/delete_video" }) {
			for (String src : new String[] { "/WEB-INF/keep.txt", "/public/../keep.txt" }) {
				Path kept = Files.write(webapp.resolve(src.substring(1)).normalize(), new byte[] { 1 });

				post(path, "src=" + URLEncoder.encode(src, StandardCharsets.UTF_8));

				assertTrue(Files.exists(kept), path + " deleted " + src);
			}
		}
	}

	@Test
	void resizesAnImage() throws Exception {
		String link = link(upload("/upload_image_resize", "file", "photo.jpg", "image/jpeg", png(600, 400)));
		assertServed(link);
		BufferedImage image = ImageIO.read(file(link).toFile());
		assertEquals(300, image.getWidth());
		assertEquals(300, image.getHeight());
	}

	@Test
	void validatesUploads() throws Exception {
		assertServed(link(
				upload("/upload_file_validation", "myFile", "any.bin", "application/octet-stream", new byte[10])));
		assertServed(link(upload("/upload_image_validation", "myImage", "square.png", "image/png", png(10, 10))));
		assertTrue(upload("/upload_image_validation", "myImage", "wide.gif", "image/png", png(20, 10)).has("error"));
		assertTrue(upload("/upload_image", "file", "page.html", "text/html", new byte[] { 1 }).has("error"));
	}

	@Test
	void signsAmazonS3Uploads() throws Exception {
		HttpResponse<String> response = get("/amazon_hash");
		assertEquals(200, response.statusCode());
		JsonObject params = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonObject("params");
		assertEquals("AWS4-HMAC-SHA256", params.get("x-amz-algorithm").getAsString());
		assertTrue(params.get("x-amz-signature").getAsString().matches("[0-9a-f]{64}"));
	}
}
