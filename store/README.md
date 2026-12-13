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

## Updating the stores

- **CurseForge:** by hand on the project's edit page, once the release is published. Its upload API only takes files.
- **Modrinth** (from v0.9): its API can change all of this. The fields map like this:

| Here | Modrinth API |
| --- | --- |
| `name` | `title` of the project |
| `summary` | `description` of the project |
| `description.md` | `body` of the project |
| `title`, `description` of a gallery entry | the parameters of the same name |
| First in `gallery` | `featured` |
| Position in `gallery` | `ordering` |
| Extension of `file` | `ext` |

Modrinth identifies an existing gallery image by its URL and cannot replace the picture behind it, so a changed image is
deleted and added again.
