// Shared pages: the download page and the changelog show the newest content in every docs version, the download page
// names the newest Scoreline per Minecraft version from update.json, and the changelog opens at the visited version's
// entry. A failed request leaves the page as it was built; nothing here throws.
(function () {
  'use strict';

  const SHARED_PAGES = /^(download|changelog)\//;

  // The version's root from Material's settings: base is the relative path from the page to it ("..", ".")
  function versionRoot() {
    const config = JSON.parse(document.getElementById('__config').textContent);
    return new URL(config.base.replace(/\/?$/, '/'), location.href);
  }

  async function fetchOk(url) {
    const response = await fetch(url);
    if (!response.ok) {
      throw new Error(url + ': ' + response.status);
    }
    return response;
  }

  // The entry of versions.json whose version or alias is the visited segment; null for dev or an unknown one
  async function visitedEntry(siteRoot, segment) {
    const versions = await (await fetchOk(new URL('versions.json', siteRoot))).json();
    const entry = versions.find((v) => v.version === segment || v.aliases.includes(segment));
    return entry && entry.version !== 'dev' ? entry : null;
  }

  // Replaces the article and the table of contents with those of the same page in the newest version. The path, and
  // so the depth, is the same, so relative links stay right
  async function showNewestContent(siteRoot, page) {
    const html = await (await fetchOk(new URL('latest/' + page, siteRoot))).text();
    const newest = new DOMParser().parseFromString(html, 'text/html');
    for (const selector of ['article.md-content__inner', 'nav.md-nav--secondary']) {
      const built = document.querySelector(selector);
      const loaded = newest.querySelector(selector);
      if (built && loaded) {
        built.replaceWith(document.importNode(loaded, true));
      }
    }
  }

  // Fills each data-newest-for="<Minecraft version>" element with update.json's newest Scoreline for it, and points its
  // link, to the changelog, at that version's entry
  async function showNewestVersions(siteRoot) {
    const cells = document.querySelectorAll('[data-newest-for]');
    if (cells.length === 0) {
      return;
    }
    const update = await (await fetchOk(new URL('update.json', siteRoot))).json();
    for (const cell of cells) {
      const newest = (update.promos || {})[cell.dataset.newestFor + '-latest'];
      if (newest) {
        cell.textContent = newest;
        const link = cell.closest('a');
        if (link) {
          link.hash = newest;
        }
      }
    }
  }

  // The changelog entry whose heading starts with the prefix, such as "0.3.0 " or "0.3."
  function findEntry(prefix) {
    return Array.from(document.querySelectorAll('article h2')).find((h) => h.textContent.trim().startsWith(prefix));
  }

  // Scrolls to the address's anchor again, which the browser found in the built article. An anchor that is a Scoreline
  // version, as the download page links it (changelog/#0.3.0), opens that version's entry; the changelog without an
  // anchor opens at the visited version's newest entry. dev and an unknown version have no entry: only the anchor counts
  function scrollToEntry(entry, page) {
    let target = null;
    if (location.hash) {
      const anchor = decodeURIComponent(location.hash.slice(1));
      target = document.getElementById(anchor) || findEntry(anchor + ' ');
    } else if (entry && page.startsWith('changelog/')) {
      target = findEntry(entry.version + '.');
    }
    if (target && target.id) {
      // A real anchor navigation, unlike history.replaceState with scrollIntoView: it makes the heading the CSS :target,
      // the only element Material keeps clear of the sticky header. replace adds no step to the browser's history
      location.replace('#' + target.id);
    }
  }

  async function run() {
    const root = versionRoot();
    const siteRoot = new URL('../', root);
    const segment = root.pathname.split('/').filter(Boolean).pop();
    const page = location.pathname.startsWith(root.pathname) ? location.pathname.slice(root.pathname.length) : '';
    let entry = null;
    try {
      entry = await visitedEntry(siteRoot, segment);
      if (entry && SHARED_PAGES.test(page) && !entry.aliases.includes('latest')) {
        await showNewestContent(siteRoot, page);
      }
    } catch (error) {
      console.warn('Scoreline docs: the newest content could not be loaded', error);
    }
    if (page.startsWith('download/')) {
      try {
        await showNewestVersions(siteRoot);
      } catch (error) {
        console.warn('Scoreline docs: update.json could not be loaded', error);
      }
    }
    scrollToEntry(entry, page);
  }

  document.addEventListener('DOMContentLoaded', () => {
    run().catch((error) => console.warn('Scoreline docs: shared pages', error));
  });
})();
