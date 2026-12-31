# Testing against a test installation of PIA

All checks of this project use a mock server, so they need no PIA and no credentials. This page
explains an optional test against a real server. Only maintainers start it, by hand. It never
publishes to an installation in production.

The complete workflow is [examples/end-to-end.yml](examples/end-to-end.yml). It has the same two
jobs as the one for a normal publication, see [github-actions.md](github-actions.md).

## What the test needs

- A test installation of PIA with **an audience of its own**. Every test server needs one. If a test
  server had the same audience as another installation, it could use the token that it receives to
  publish there in the name of your project.
- A small test project on GitHub. Its POM names neither the address nor the audience, because the
  values in a POM win over the variables of the workflow. It contains
  [examples/publish/.mvn/publish-settings.xml](examples/publish/.mvn/publish-settings.xml) in its
  `.mvn` folder.
- The test project and its product are registered in the test installation.
- The environment `pia-test` in the settings of the repository. It accepts only the main branch, and
  the main branch is protected.

The service behind the test installation must not be one that is used in production.

## Run the test

1. Replace the address and the audience in the last step of the workflow by those of the test
   installation.
2. Start the workflow "End-to-end test" on the main branch.
3. The log of the second job shows the address of the test installation, its audience, and the
   result `accepted`.
4. The log also shows an address for following the processing. Open it with an account of the
   service behind the test installation. It shows the product and the version.

If the result is another one, the message in the log says what to correct.
