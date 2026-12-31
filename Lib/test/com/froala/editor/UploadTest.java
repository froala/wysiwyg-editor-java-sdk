package com.froala.editor;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.froala.editor.file.FileOptions;
import com.froala.editor.file.FileValidation;
import com.froala.editor.image.ImageOptions;

class UploadTest {

	@TempDir
	Path root;

	private Path uploads;

	@BeforeEach
	void createUploadFolder() throws Exception {
		uploads = Files.createDirectory(root.resolve("public"));
	}

	private static byte[] png(int width, int height) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", out);
		return out.toByteArray();
	}

	private Path stored(Map<Object, Object> response) {
		return root.resolve(((String) response.get("link")).substring(1));
	}

	private long uploadCount() throws Exception {
		try (var files = Files.list(uploads)) {
			return files.count();
		}
	}

	@Test
	void uploadsAnImageUnchanged() throws Exception {
		byte[] content = png(20, 10);

		Map<Object, Object> response = Image.upload(
				FakeRequest.multipart(root, "file", "photo.png", "image/png", content), "/public/");

		assertTrue(((String) response.get("link")).matches("/public/[0-9a-f]{40}\\.png"));
		assertArrayEquals(content, Files.readAllBytes(stored(response)));
	}

	@Test
	void namesEveryUploadDifferently() throws Exception {
		Set<String> names = new HashSet<>();
		for (int i = 0; i < 5000; i++) {
			names.add(Utils.generateUniqueString());
		}

		assertEquals(5000, names.size());
	}

	@Test
	void reportsAFolderThatIsNotOnDisk() {
		Exception upload = assertThrows(Exception.class, () -> Image.upload(
				FakeRequest.multipart(null, "file", "photo.png", "image/png", new byte[] { 1 }), "/public/"));
		assertEquals("The upload folder is not available on disk: /public/", upload.getMessage());

		Exception unmapped = assertThrows(Exception.class, () -> Image.list(FakeRequest.get(null), "/public/"));
		assertEquals("The image folder is not available on disk: /public/", unmapped.getMessage());

		Exception missing = assertThrows(Exception.class, () -> Image.list(FakeRequest.get(root), "/missing/"));
		assertEquals("The image folder is not available on disk: /missing/", missing.getMessage());
	}

	@Test
	void uploadsAFile() throws Exception {
		byte[] content = "hello".getBytes("UTF-8");

		Map<Object, Object> response = File.upload(
				FakeRequest.multipart(root, "file", "notes.txt", "text/plain", content), "/public/");

		assertArrayEquals(content, Files.readAllBytes(stored(response)));
	}

	@Test
	void uploadsAVideo() throws Exception {
		byte[] content = { 1, 2, 3 };

		Map<Object, Object> response = Video.upload(
				FakeRequest.multipart(root, "file", "clip.mp4", "video/mp4", content), "/public/");

		assertArrayEquals(content, Files.readAllBytes(stored(response)));
	}

	@Test
	void resizesToTheExactSize() throws Exception {
		ImageOptions options = new ImageOptions();
		options.setResize(30, 30, false);

		BufferedImage image = ImageIO.read(stored(Image.upload(
				FakeRequest.multipart(root, "file", "photo.png", "image/png", png(100, 50)), "/public/", options))
				.toFile());

		assertEquals(30, image.getWidth());
		assertEquals(30, image.getHeight());
	}

	@Test
	void resizesKeepingTheAspectRatio() throws Exception {
		ImageOptions options = new ImageOptions();
		options.setResize(30, 30, true);

		BufferedImage image = ImageIO.read(stored(Image.upload(
				FakeRequest.multipart(root, "file", "photo.png", "image/png", png(100, 50)), "/public/", options))
				.toFile());

		assertEquals(30, image.getWidth());
		assertEquals(15, image.getHeight());
	}

	@Test
	void refusesADisallowedTypeAndRemovesIt() throws Exception {
		Exception error = assertThrows(Exception.class, () -> Image.upload(
				FakeRequest.multipart(root, "file", "page.html", "text/html", new byte[] { 1 }), "/public/"));

		assertEquals("File does not meet the validation.", error.getMessage());
		assertEquals(0, uploadCount());
	}

	@Test
	void removesARejectedUploadWhateverItsExtension() throws Exception {
		for (String name : new String[] { "shell.p_hp", "a.x-y", "b.tar-gz", "c.p\u00f1g", "d.", "e" }) {
			assertThrows(Exception.class, () -> Image.upload(
					FakeRequest.multipart(root, "file", name, "text/html", new byte[] { 1 }), "/public/"), name);
			assertThrows(Exception.class, () -> Video.upload(
					FakeRequest.multipart(root, "file", name, "text/html", new byte[] { 1 }), "/public/"), name);
			assertEquals(0, uploadCount(), name);
		}
	}

	@Test
	void appliesCustomValidation() throws Exception {
		FileOptions options = new FileOptions();
		options.setFieldname("myFile");
		options.setValidation(new FileValidation((path, mimeType) -> new java.io.File(path).length() <= 3));

		File.upload(FakeRequest.multipart(root, "myFile", "a.bin", "application/octet-stream", new byte[3]),
				"/public/", options);
		assertEquals(1, uploadCount());

		assertThrows(Exception.class, () -> File.upload(
				FakeRequest.multipart(root, "myFile", "b.zip", "application/octet-stream", new byte[4]), "/public/",
				options));
		assertEquals(1, uploadCount());
	}

	@Test
	void reportsAWrongFieldName() {
		Exception error = assertThrows(Exception.class, () -> Image.upload(
				FakeRequest.multipart(root, "other", "photo.png", "image/png", new byte[] { 1 }), "/public/"));

		assertEquals("Fieldname is not correct. It must be: file", error.getMessage());
	}

	@Test
	void refusesARequestThatIsNotMultipart() {
		Exception error = assertThrows(Exception.class,
				() -> Image.upload(FakeRequest.get(root), "/public/"));

		assertEquals("Invalid contentType. It must be multipart/form-data", error.getMessage());
	}

	@Test
	void deletesFiles() throws Exception {
		String name = "0123456789abcdef0123456789abcdef01234567";
		for (String file : List.of(name + ".png", name + ".txt", name + ".mp4", "named.png")) {
			Files.write(uploads.resolve(file), new byte[] { 1 });
		}

		Image.delete(FakeRequest.get(root), "/public/" + name + ".png");
		File.delete(FakeRequest.get(root), "/public/" + name + ".txt");
		Video.delete(FakeRequest.get(root), "/public/" + name + ".mp4");
		File.delete(FakeRequest.get(root), "/public/named.png");
		assertEquals(1, uploadCount());

		Image.delete(FakeRequest.get(root), "/public/named.png", "/public/");

		assertEquals(0, uploadCount());
	}

	@Test
	void deletesOnlyInsideTheUploadFolder() throws Exception {
		Files.write(uploads.resolve("photo.png"), new byte[] { 1 });
		Files.createDirectories(root.resolve("WEB-INF"));
		for (String name : List.of("index.html", "WEB-INF/web.xml")) {
			Files.write(root.resolve(name), new byte[] { 1 });
		}

		for (String src : new String[] { "/index.html", "/public/../index.html", "/WEB-INF/web.xml",
				"/web-inf/web.xml", "/public", "public/photo.png", null }) {
			Image.delete(FakeRequest.get(root), src, "/public/");
			File.delete(FakeRequest.get(root), src);
		}
		Image.delete(FakeRequest.get(null), "/public/photo.png", "/public/");

		// Tomcat reads "//WEB-INF" as "/WEB-INF".
		String hidden = "WEB-INF/0123456789abcdef0123456789abcdef01234567.png";
		Files.write(root.resolve(hidden), new byte[] { 1 });
		for (String src : new String[] { "//WEB-INF/web.xml", "///WEB-INF/web.xml", "/public//photo.png" }) {
			File.delete(FakeRequest.get(root), src, "/");
		}
		File.delete(FakeRequest.get(root), "//" + hidden);
		assertTrue(Files.exists(root.resolve(hidden)));

		assertTrue(Files.exists(root.resolve("index.html")));
		assertTrue(Files.exists(root.resolve("WEB-INF/web.xml")));
		assertTrue(Files.exists(uploads.resolve("photo.png")));

		Image.delete(FakeRequest.get(root), "/public/photo.png", "/public/");
		assertEquals(0, uploadCount());
	}

	@Test
	void ignoresDeletingAMissingFile() {
		Image.delete(FakeRequest.get(root), "/public/missing.png");

		assertFalse(Files.exists(uploads.resolve("missing.png")));
	}

	@Test
	void listsOnlyImages() throws Exception {
		Files.write(uploads.resolve("photo.png"), new byte[] { 1 });
		Files.write(uploads.resolve("notes.txt"), new byte[] { 1 });

		List<Object> images = Image.list(FakeRequest.get(root), "/public/", "/thumbs/");

		assertEquals(List.of(Map.of("url", "/public/photo.png", "thumb", "/thumbs/photo.png", "name", "photo.png")),
				images);
	}
}
