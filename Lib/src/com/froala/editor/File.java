package com.froala.editor;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.FilenameUtils;

import com.froala.editor.file.FileOptions;
import com.froala.editor.image.ImageOptions;

import net.coobird.thumbnailator.Thumbnails;
import net.coobird.thumbnailator.Thumbnails.Builder;

/**
 * File functionality.
 *
 * @author florin@froala.com
 */
public final class File {

	/**
	 * Content type string used in http multipart.
	 */
	public static final String multipartContentType = "multipart/form-data";

	/**
	 * Private constructor.
	 */
	private File() {

	}

	/**
	 * File default options.
	 */
	public static final FileOptions defaultOptions = new FileOptions();

	/**
	 * Uploads a file to disk.
	 *
	 * @param req
	 *            Servlet HTTP request.
	 * @param fileRoute
	 *            Route Server route where the file will be uploaded. This route
	 *            must be public to be accesed by the editor.
	 * @return Object with link.
	 * @throws Exception
	 */
	public static Map<Object, Object> upload(HttpServletRequest req, String fileRoute) throws Exception {

		return upload(req, fileRoute, defaultOptions);
	}

	/**
	 * Uploads a file to disk.
	 *
	 * @param req
	 *            Servlet HTTP request.
	 * @param fileRoute
	 *            Server route where the file will be uploaded. This route must
	 *            be public to be accesed by the editor.
	 * @param options
	 *            File options. Defaults to {@link #defaultOptions} which has
	 *            </br>
	 *            Fieldname: "file" </br>
	 *            Validation:
	 *            <ul>
	 *            <li>Extensions: "txt", "pdf", "doc"</li>
	 *            <li>Mime Types: "text/plain", "application/msword",
	 *            "application/x-pdf", "application/pdf"</li>
	 *            </ul>
	 * @return Object with link.
	 * @throws Exception
	 */
	public static Map<Object, Object> upload(HttpServletRequest req, String fileRoute, FileOptions options)
			throws Exception {

		if (options == null) {
			options = defaultOptions;
		}

		if (req.getContentType() == null || req.getContentType().toLowerCase().indexOf(multipartContentType) == -1) {

			throw new Exception("Invalid contentType. It must be " + multipartContentType);
		}

		Part filePart = req.getPart(options.getFieldname());

		if (filePart == null) {
			throw new Exception("Fieldname is not correct. It must be: " + options.getFieldname());
		}

		// Generate random name.
		String extension = FilenameUtils.getExtension(Utils.getFileName(filePart));
		extension = (extension != null && extension != "") ? "." + extension : extension;
		String name = Utils.generateUniqueString() + extension;

		String linkName = fileRoute + name;

		InputStream fileContent = filePart.getInputStream();

		// Look up the folder, not the new file. Tomcat remembers for a few seconds
		// that a path it was asked for doesn't exist, so the link would return 404.
		int nameStart = linkName.lastIndexOf('/') + 1;
		String absoluteFolderPath = getAbsoluteServerPath(req, linkName.substring(0, nameStart));
		if (absoluteFolderPath == null) {
			throw new Exception("The upload folder is not available on disk: " + fileRoute);
		}

		java.io.File targetFile = new java.io.File(absoluteFolderPath, linkName.substring(nameStart));

		// Resize image.
		if (options instanceof ImageOptions && ((ImageOptions) options).getResizeOptions() != null) {

			ImageOptions.ResizeOptions imageOptions = ((ImageOptions) options).getResizeOptions();

			Builder<? extends InputStream> thumbnailsBuilder = Thumbnails.of(fileContent);

			// Check aspect ratio.
			int newWidth = imageOptions.getNewWidth();
			int newHeight = imageOptions.getNewHeight();
			if (imageOptions.getKeepAspectRatio()) {
				thumbnailsBuilder = thumbnailsBuilder.size(newWidth, newHeight);
			} else {
				thumbnailsBuilder = thumbnailsBuilder.forceSize(newWidth, newHeight);
			}

			thumbnailsBuilder.toFile(targetFile);
		} else {
			FileUtils.copyInputStreamToFile(fileContent, targetFile);
		}

		if (options.getValidation() != null
				&& !options.getValidation().check(targetFile.getPath(), filePart.getContentType())) {

			targetFile.delete();
			throw new Exception("File does not meet the validation.");
		}

		Map<Object, Object> linkObject = new HashMap<Object, Object>();
		linkObject.put("link", linkName);
		return linkObject;
	}

	/**
	 * Get absolute server path.
	 *
	 * @param req
	 *            Used to get the servlet context.
	 * @param relativePath
	 *            Relative path.
	 * @return Absolute path.
	 */
	public static String getAbsoluteServerPath(HttpServletRequest req, String relativePath) {
		return req.getServletContext().getRealPath(relativePath);
	}

	/**
	 * Delete a file the SDK uploaded. The path comes from the browser, so only a
	 * file named the way {@link #upload} names files is deleted, and never one in
	 * WEB-INF or META-INF or outside the web application. Use
	 * {@link #delete(HttpServletRequest, String, String)} to keep it to the upload
	 * folder.
	 *
	 * @param req
	 *            Used to get the servlet context.
	 * @param src
	 *            Server file path.
	 */
	public static void delete(HttpServletRequest req, String src) {
		if (src != null && src.substring(src.lastIndexOf('/') + 1).matches("[0-9a-f]{40}(\\.[A-Za-z0-9]+)?")) {
			delete(req, src, "/");
		}
	}

	/**
	 * Delete a file from disk, only if it is in the given folder. Anything else is
	 * left alone, as are paths the server can't map to disk.
	 *
	 * @param req
	 *            Used to get the servlet context.
	 * @param src
	 *            Server file path.
	 * @param folder
	 *            Server folder the files were uploaded to, such as "/public/".
	 */
	public static void delete(HttpServletRequest req, String src, String folder) {

		// Tomcat reads "//" as "/", so "//WEB-INF/" would get past the check below.
		if (src == null || folder == null || !src.startsWith("/") || src.contains("\\") || src.contains("//")) {
			return;
		}
		String prefix = folder.endsWith("/") ? folder : folder + "/";
		String upper = src.toUpperCase(Locale.ROOT);
		if (!src.startsWith(prefix) || upper.startsWith("/WEB-INF/") || upper.startsWith("/META-INF/")) {
			return;
		}
		for (String segment : src.split("/")) {
			if (segment.equals("..") || segment.equals(".")) {
				return;
			}
		}

		String filePath = getAbsoluteServerPath(req, src);
		if (filePath == null) {
			return;
		}

		java.io.File file = new java.io.File(filePath);
		if (file.isFile()) {
			file.delete();
		}
	}
}
