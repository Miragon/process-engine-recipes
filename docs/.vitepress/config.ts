// The background pages of the recipes, built with the Miragon docs kit (@miragon/docs-starter). The
// kit sets everything else: base from DOCS_BASE, theme, colours light and dark, GitHub anchors,
// Mermaid, search, the legal row.
import { miragonDocs } from "@miragon/docs-starter"
import { linksOutsideDocsToGitHub } from "./repository-links"

const repo = "Miragon/process-engine-recipes"

export default miragonDocs({
  repo,
  title: "Miragon Process Engine Recipes",
  description:
    "Find the recipe for your process-engine problem, and read why the problem exists and which alternatives there are.",
  // Shows the GitHub icon without a star count while the repository has only a few stars.
  githubStars: false,
  footerMessage: "Released under the MIT License.",
  // docs/README.md is the index on GitHub and the start page of the site.
  rewrites: { "README.md": "index.md" },
  markdown: { config: (md) => md.use(linksOutsideDocsToGitHub, repo) },
  nav: [
    { text: "What do you want to solve?", link: "/" },
    { text: "FAQ", link: "/faq" },
  ],
  sidebar: [
    {
      text: "Start",
      items: [
        { text: "What do you want to solve?", link: "/" },
        { text: "FAQ", link: "/faq" },
      ],
    },
    {
      text: "Background",
      items: [
        { text: "Testing a process with its real delegates", link: "/concepts/embedded-process-tests" },
        { text: "Sending process events to other systems", link: "/concepts/engine-plugin-history-events" },
      ],
    },
    { text: "Reference", items: [{ text: "Sources", link: "/sources" }] },
  ],
})
