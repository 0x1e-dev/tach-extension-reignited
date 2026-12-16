# Volume sync problem (Mihon and Kavita)

**Status: open, waiting for Mihon.** Last updated 2026-12-16.

## What you may notice

- After you add a series to your library, volumes you have not read show up as read (for example volumes 1-4).
- After you finish a volume (for example volume 5), the Kavita tracker can mark many earlier volumes as read, in Mihon and on the Kavita server. In our test the Kavita web UI showed volumes 1-10 as read afterwards.

We have only seen this with series whose files are single volumes, and only on Mihon 0.21.3. Other apps (Komikku and others) are not checked.

## Why it happens

Kavita tracks volume progress through a tracker API that accepts one number. Kavita itself encodes volume `n` as the chapter number `n / 10000` for this (volume 1 is `0.0001`), and the extension passes that number on.

Mihon 0.21.3 rounds every chapter number to 3 decimals, including numbers that come from a source. Volumes 1-4 all become `0.000` and volumes 5-14 all become `0.001`, so the tracker cannot tell them apart and marks the whole group as read.

The extension cannot fix this on library 1.6: no number with 3 decimals keeps both the volume order and the sync with Kavita.

## Status

- **2026-12-08:** reported to Mihon ([mihonapp/mihon#4422](https://github.com/mihonapp/mihon/issues/4422)). The maintainers closed it as not planned. They see the cause in Kavita representing volumes as fractional chapter numbers, and treat a tracker rework as a separate request.
- **Mihon development version:** already has the source API of extension library 1.7, which gives extensions separate `volume` and `number` fields. It is not released, and as far as we checked it does not change the rounding or the trackers.
- **This fork:** a port to library 1.7 is ready on the branch [`tachiyomix-1.7`](https://github.com/0x1e-dev/tach-extension-reignited/tree/tachiyomix-1.7) and was tested on a Mihon development build. It sends volumes as volumes, so nothing is marked as read by mistake. The price is that reading progress of single-file volumes is no longer synced to Kavita through the tracker.
- **Blocking us:** stable Mihon only loads extensions built for library 1.6, and library 1.7 itself is not released yet. We will publish the port once a stable Mihon accepts it. There is no date.

This page will be updated when something changes.

## What you can do now

- Do not rely on the tracker's read status for series made of volumes. Check Kavita after adding a series or finishing a volume.
- If volumes were marked as read by mistake on the server, mark them as unread in Kavita.
