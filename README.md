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

2. Add the libraries it needs. This copies them to `Lib/target/dependency`:

```
mvn -pl Lib dependency:copy-dependencies -DincludeScope=runtime
```

### IDE

Import the repository as an existing Maven project in Eclipse, IntelliJ IDEA or VS Code.

## Run the examples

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
