# Third-party notices in Enfold

The About sheet opens Settings > Third-party licenses instead of linking to
Enfold's repository. The in-app list groups important included dependencies,
fonts, and model assets. It deliberately does not represent a complete
software bill of materials or change Enfold's source availability.

The model section is driven by assets in the installed build. ReAligned and
Vosk model notices are visible only when their corresponding preview assets are
bundled. A runtime library can still appear without a model, such as the Vosk
Android runtime. Google ML Kit's provider terms and the SQLite public-domain
statement link to their publishers; other displayed license texts are bundled
and can be read offline.

Before formal distribution, audit the resolved release runtime dependency
graph (including transitives), each asset or model pack, and required copyright
and NOTICE texts. Do not infer that shutting a repository or showing an
in-app notice satisfies all distribution obligations.

Reference sources: [Google ML Kit terms](https://developers.google.com/ml-kit/terms)
and [SQLite copyright](https://www.sqlite.org/copyright.html).
