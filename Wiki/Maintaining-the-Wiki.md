# Maintaining the Wiki

Edit the English Markdown pages in the repository's `Wiki/` directory. Add new pages to `Home.md` and `_Sidebar.md`. Use simple hyphenated filenames. Within the source tree, link to pages by filename with a `.md` extension. During sync, those links are converted to Wiki page links. Repository links beginning with `../` become links to the matching repository commit.

## One-time setup

1. Enable **Wikis** in the repository's settings. Open the **Wiki** tab and create its initial page so GitHub initializes the separate `.wiki.git` repository.
2. Add the Actions repository secret `WIKI_TOKEN`. Use a GitHub credential that can edit this Wiki over HTTPS. On GitHub.com a personal access token (classic) with `public_repo` for a public repository or `repo` for a private repository is a practical option, subject to the owner's credential policy and Wiki permissions. Do not write the token in a configuration file or commit.
3. Merge the changes into the repository's configured default branch. The workflow runs on relevant pushes to that branch. Use **Actions → Sync Wiki → Run workflow** on the default branch to verify the first sync.

[GitHub Wiki setup and Git remote](https://docs.github.com/en/communities/documenting-your-project-with-wikis/adding-or-editing-wiki-pages) · [GitHub token permissions](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/managing-your-personal-access-tokens)

## Sync behavior

The workflow copies managed pages, removes pages deleted from `Wiki/` after a previous sync, and preserves pages managed outside that directory. A direct edit of a managed page can be overwritten by the next run. The job compares changes before committing and never force-pushes. Open the workflow run log to diagnose missing permissions or a missing initial Wiki page. [Workflow source](../.github/workflows/wiki.yml)

## Release candidate checks

The current build generates local binary, source and Javadoc JARs, plus a trial ZIP with Maven repository layout. To sign locally with an existing configured signing identity, run `generateTrialBundle -PsignRelease=true`. Signing is separate from uploading. Keep signing keys and passwords out of the repository. The test candidate stays at `2.0.0-rc.2` pending application testing and release approval.

[Trial validation](../docs/phase-10.md) · [Apache License 2.0](../LICENSE)
