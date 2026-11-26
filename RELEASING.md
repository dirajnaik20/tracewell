# Releasing Tracewell to Maven Central

Tracewell is published as `io.github.dirajnaik20:<artifact>` with the
[gradle-maven-publish-plugin](https://github.com/vanniktech/gradle-maven-publish-plugin). A release uploads six
artifacts: `tracewell-android`, `tracewell-android-noop`, `tracewell-okhttp`, `tracewell-okhttp-noop`,
`tracewell-core` and `tracewell-core-android`.

## One-time setup

1. **Maven Central account.** Sign in at [central.sonatype.com](https://central.sonatype.com) with the
   `dirajnaik20` GitHub account. The `io.github.dirajnaik20` namespace is verified automatically; check it under
   **Namespaces**.
2. **Publishing token.** In the portal, open your account and choose **Generate User Token**. Keep the username and
   password it shows.
3. **Signing key.** Maven Central only accepts signed files.

   ```bash
   gpg --full-generate-key                                # RSA 4096, with a passphrase
   gpg --list-secret-keys --keyid-format short            # note the 8-character ID after "rsa4096/"
   gpg --keyserver keyserver.ubuntu.com --send-keys <KEY_ID>
   ```

4. **Credentials on this machine.** Put these in `~/.gradle/gradle.properties`, never in the repository:

   ```properties
   mavenCentralUsername=<token username>
   mavenCentralPassword=<token password>
   signAllPublications=true
   signingInMemoryKeyId=<KEY_ID>
   signingInMemoryKeyPassword=<key passphrase>
   signingInMemoryKey=<the key as one line, from the command below>
   ```

   ```bash
   gpg --export-secret-keys --armor <KEY_ID> | grep -v '\-\-' | grep -v '^=.' | tr -d '\n'
   ```

   Signing lives here, not in the project's `gradle.properties`, so `publishToMavenLocal` keeps working without a key.

## Each release

1. Set the version in [gradle.properties](./gradle.properties) (`VERSION_NAME`) and in the coordinates in
   [README.md](./README.md).
2. Check the build:

   ```bash
   ./gradlew :sdk:testAndroidHostTest :tracewell-android:testDebugUnitTest :samples:android:verifyReleaseHasNoTracewell
   ```

3. Upload:

   ```bash
   ./gradlew publishToMavenCentral
   ```

4. In the portal under **Deployments**, wait for validation to pass, check the files, and press **Publish**. Files
   appear on [repo1.maven.org](https://repo1.maven.org/maven2/io/github/dirajnaik20/) within about 30 minutes, and in
   search later.

   Once you trust the process, `./gradlew publishAndReleaseToMavenCentral` uploads and publishes in one step.

5. Tag the release:

   ```bash
   git tag v0.1.0 && git push origin v0.1.0
   ```

A published version can't be changed or deleted, so a fix always needs a new version number.
