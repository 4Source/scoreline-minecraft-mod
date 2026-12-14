# Store listing

The project page of Scoreline on the mod stores. These files are the source: change them here first, then on the store.
A release tag therefore also holds the listing that belongs to that version.

| File | Content |
| --- | --- |
| `listing.json` | Project name, summary and the gallery in display order |
| `description.md` | The description, exactly as it goes to the store |
| `images/` | The gallery images |

## Rules

- Keep the sections of `description.md` and their order. A release edits only the sections it affects.
- Write what the mod does, not what is new. News belongs in the changelog.
- Name an image after what it shows, without a number or version. A new screenshot of the same thing replaces the file.
- Give every gallery image its own title.
- On CurseForge, feature every image: the featured ones form the carousel on the description page. Modrinth features only
  one image, which is always the first of the gallery.
- Keep each image below 5 MiB, the limit of Modrinth's gallery.

## Sections of the description

| Section | What belongs in it |
| --- | --- |
| Pitch | One short paragraph without a heading, then the beta note until 1.0 |
| What you get | At most six bullets. A new feature joins a bullet or replaces one, and links to its docs page where that helps |
| Where to install it | What players see with the mod on the server, the client or both |
| For server admins | Setup, limits and who can see which stats |
| Mods with Scoreline stats | A collapsed list of the mods that add stats through the API, one line each in alphabetical order. A mod joins it from the discussion [Mods that use Scoreline's API](https://github.com/4Source/scoreline-minecraft-mod/discussions/34). The list is collapsed with `<div class="spoiler">`, since CurseForge shows `<details>` as text; its button always reads "Show spoiler", so the line above says what is inside. Keep the empty lines between the HTML tags and the Markdown, or the Markdown inside does not render |
| Planned | At most three items, each removed once it is released |

Limitations belong in the docs. The stores have their own fields for the wiki and source links and show the changelog with
each file, so the description does not repeat them.

## Updating the stores

- **CurseForge:** by hand on the project's edit page, once the release is published. Its upload API only takes files.
- **Modrinth** (from v0.12): its API can change all of this. The fields map like this:

| Here | Modrinth API |
| --- | --- |
| `name` | `title` of the project |
| `summary` | `description` of the project |
| `description.md` | `body` of the project, with the spoiler `<div class="spoiler">` … `</div>` turned into `<details>` … `</details>` |
| `title`, `description` of a gallery entry | the parameters of the same name |
| First in `gallery` | `featured` |
| Position in `gallery` | `ordering` |
| Extension of `file` | `ext` |

Modrinth identifies an existing gallery image by its URL and cannot replace the picture behind it, so a changed image is
deleted and added again.
