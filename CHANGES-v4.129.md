# LearnVault 4.129 — Community part 2b (communities)
- Menu button (top-left of the Community tab) opens the drawer: Communities, Home feed, the feed filters, My profile. Projects, Champions and Tools are listed as "Soon" (part 3).
- Communities page: "All posts" card, "Your communities", "Popular communities", New community (name, about, rules; the worker's errors are explained: name taken, too new, bad name, limit of 3, wait time).
- Open a community: header with members, owner, about, rules, Join / Leave, Delete (your own, with confirm); its feed is loaded with `&cid=`; you can post only after joining.
- New post: inside a community it says "Posting in ..."; on the home feed you can pick "Post to everyone" or one of your joined communities (`cid` is sent like the old page did).
- Profile menu: Block / Unblock and Report profile (reasons list, `POST /community/report-user`).
- https profile photos are now shown (Coil `AsyncImage`), with the letter circle underneath while they load.
- New hand-kept icons `c_menu`, `c_proj`, `c_cup`, `c_tool`.
- NOT compiled (no Android SDK here). Run the GitHub build first.
- Still to do: file/photo attach to a post and showing attached files/images in posts, Projects, Champions, Tools, onboarding/sign-in screens.
