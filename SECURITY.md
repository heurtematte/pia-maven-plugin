# Security

## Report a weakness

Do not describe a weakness in an issue or in a pull request, because everybody can read them. Use
the [private report](../../security/advisories/new) of GitHub instead. You also find it under the
tab "Security", with the button "Report a vulnerability".

Name the version of the plugin, and say what an attacker can do and how you have found it. Replace
every identity token, password and API key in logs and examples.

The maintainers of the plugin answer the report. They talk with you in the report until the
corrected version is available. Then they publish an advisory that names the affected versions.

Report a weakness of the website with the documentation in the same way, for example a page that
shows a wrong command or loads something from elsewhere. Name the page instead of the version.

A weakness of PIA itself belongs to [its own project](https://github.com/eclipse-csi/pia/security).

## Versions that get a correction

Only the newest version gets a correction. Maven Central never removes a version, so an affected one
stays there. Its page on GitHub then gets a note that names the corrected version.
