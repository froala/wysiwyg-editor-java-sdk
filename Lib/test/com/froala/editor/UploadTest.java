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
import java.util.List;
import java.util.Map;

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
		for (String name : List.of("image.png", "file.txt", "video.mp4")) {
			Files.write(uploads.resolve(name), new byte[] { 1 });
		}

		Image.delete(FakeRequest.get(root), "/public/image.png");
		File.delete(FakeRequest.get(root), "/public/file.txt");
		Video.delete(FakeRequest.get(root), "/public/video.mp4");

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
