# Froala WYSIWYG Editor Java SDK

Easing the [Froala WYSIWYG HTML Editor](https://github.com/froala/wysiwyg-editor) server side integration in Java projects.

## Supported versions

| SDK version | Java | Servlet container |
| --- | --- | --- |
| 6.0 and later | 17 or later, tested on 17 and 25 LTS | Tomcat 10.1 or 11, or any other Servlet 6.0+ (`jakarta.servlet`) container |
| 5.x and earlier | 1.5 or later | Servlet 3.x or 4.0 (`javax.servlet`), such as Tomcat 9 |

### Upgrading from 5.x

Version 6.0 uses `jakarta.servlet` instead of `javax.servlet`. Your application has to run on a `jakarta.servlet` container, and its own imports have to change from `javax.servlet` to `jakarta.servlet`. If you can't move yet, stay on 5.x.

Deleting is stricter in 6.0, because the path comes from the browser. `File.delete(request, src)` (and the `Image` and `Video` versions) now only deletes a file named the way the SDK names uploads, and never one in `WEB-INF` or `META-INF` or outside your web application. To keep deletes to your upload folder, pass it as well: `Image.delete(request, src, "/public/")`.

If you added the 5.x jar by hand, remove it and the jars you copied from `Lib/lib` (Commons IO, Gson, Thumbnailator, Commons Codec and Commons Lang), then add 6.0 and its libraries as described under [Installation](#installation). 6.0 doesn't need Commons Codec or Commons Lang.

## Build

You need JDK 17 or later (JDK 25 LTS is recommended) and [Maven](https://maven.apache.org/) 3.9 or later.

```
mvn install
```

This builds the SDK and the examples, runs the tests and adds the SDK to your local Maven repository.

## Installation

### Maven

The SDK is published to Maven Central. Add it to your project:

```xml
<dependency>
  <groupId>com.froala</groupId>
  <artifactId>wysiwyg-editor-java-sdk</artifactId>
  <version>6.0.0</version>
</dependency>
```

To use a version you built yourself, run `mvn install` as above first.

### Jar

1. Download `wysiwyg-editor-java-sdk-<version>.jar` from [Maven Central](https://central.sonatype.com/artifact/com.froala/wysiwyg-editor-java-sdk), or build it with `mvn -pl Lib -am package` (it's written to `Lib/target`), and add it to your project.

2. Add the libraries it needs, from Maven Central:

| Library | Version |
| --- | --- |
| [Commons IO](https://central.sonatype.com/artifact/commons-io/commons-io) (`commons-io:commons-io`) | 2.22.0 |
| [Gson](https://central.sonatype.com/artifact/com.google.code.gson/gson) (`com.google.code.gson:gson`) | 2.15.0 |
| [Thumbnailator](https://central.sonatype.com/artifact/net.coobird/thumbnailator) (`net.coobird:thumbnailator`) | 0.4.21 |

If you have this repository, this copies them to `Lib/target/dependency` instead:

```
mvn -pl Lib dependency:copy-dependencies -DincludeScope=runtime
```

Your servlet container provides `jakarta.servlet`, so don't add it to your application.

### IDE

Import the repository as an existing Maven project in Eclipse, IntelliJ IDEA or VS Code.

## Usage

Each editor action is a servlet that calls the SDK and returns its result as JSON. This one handles image uploads and saves them in the web application's `/public/` folder:

```java
import java.io.IOException;
import java.util.Map;

import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.froala.editor.Image;
import com.google.gson.Gson;

@WebServlet("/upload_image")
@MultipartConfig
public class UploadImage extends HttpServlet {

	@Override
	protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
		Map<Object, Object> result;
		try {
			result = Image.upload(request, "/public/");
		} catch (Exception e) {
			result = Map.of("error", e.toString());
		}
		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");
		response.getWriter().write(new Gson().toJson(result));
	}
}
```

Point the editor at it with `imageUploadURL: '/upload_image'`. The servlets in [`Examples/src/com/froala/examples/servlets`](Examples/src/com/froala/examples/servlets) cover the rest: file and video uploads, validation, resizing, the image manager, deleting and Amazon S3.

## Run the examples

Besides JDK 17 and Maven, you need [Node.js](https://nodejs.org/) for `npx bower install`, which downloads the editor the examples use.

```
cd Examples
npx bower install
cd ..
mvn install
mvn -pl Examples cargo:run
```

The examples run on Tomcat 11 at `http://localhost:3005/`. The Amazon S3 example reads `AWS_BUCKET`, `AWS_REGION`, `AWS_KEY_START`, `AWS_ACL`, `AWS_ACCESS_KEY` and `AWS_SECRET_ACCESS_KEY` from the environment.

## Documentation

 * [Official documentation](https://www.froala.com/wysiwyg-editor/docs/sdks/java)
 * API reference: `mvn -Prelease package` builds it in `Lib/target/reports/apidocs` and as `Lib/target/wysiwyg-editor-java-sdk-<version>-javadoc.jar`.

## Help
- Found a bug or have some suggestions? Just submit an issue.
- Having trouble with your integration? [Contact Froala Support team](http://froala.dev/wysiwyg-editor/contact).


## License

The Froala WYSIWYG Editor Java SDK is licensed under MIT license. However, in order to use Froala WYSIWYG HTML Editor plugin you should purchase a license for it.

Froala Editor has [3 different licenses](http://froala.com/wysiwyg-editor/pricing) for commercial use.
For details please see [License Agreement](http://froala.com/wysiwyg-editor/terms).
