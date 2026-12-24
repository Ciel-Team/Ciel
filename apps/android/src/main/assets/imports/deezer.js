
// Runs inside the service's own web player. It asks what the player asks; your sign-in
// never leaves the page, only the replies reach Ciel.
(() => {
  if (location.origin !== 'https://www.deezer.com' || window.ciel) return;
  const tell = (said) => window.ipc.postMessage(JSON.stringify(said));

  const PAGE = 500;
  const gateway = async (method, token, asked) => {
    const answer = await fetch(
      `/ajax/gw-light.php?method=${method}&input=3&api_version=1.0&api_token=${token}`,
      { method: 'POST', credentials: 'include', body: asked && JSON.stringify(asked) });
    if (!answer.ok) throw { status: answer.status };
    const said = await answer.json();
    // Deezer answers 200 with the failure inside.
    const failed = Object.keys(said.error ?? {});
    if (failed.length) throw { problem: failed.join() };
    return said.results;
  };
  const account = async () => {
    const { USER, checkForm } = await gateway('deezer.getUserData', '');
    if (!USER?.USER_ID) throw { status: 401 };
    return [USER, checkForm];
  };
  const cover = (id) =>
    id ? `https://cdn-images.dzcdn.net/images/playlist/${id}/250x250-000000-80-0-0.jpg` : null;

  const operations = {
    me: async () => ({ name: (await account())[0].BLOG_NAME ?? '' }),
    lists: async () => {
      const [user, token] = await account();
      const profile = await gateway('deezer.pageProfile', token,
        { USER_ID: user.USER_ID, tab: 'playlists', nb: 1000 });
      const mine = profile.TAB.playlists.data
        // Loved Tracks is listed again among them.
        .filter((it) => String(it.PLAYLIST_ID) !== String(user.LOVEDTRACKS_ID))
        .map((it) => ({ id: String(it.PLAYLIST_ID), title: it.TITLE, picture: cover(it.PLAYLIST_PICTURE) }));
      return { lists: [{ id: 'liked', title: '', picture: null }, ...mine] };
    },
    songs: async ({ id, from }) => {
      const [user, token] = await account();
      const playlist = id === 'liked' ? user.LOVEDTRACKS_ID : id;
      const { SONGS } = await gateway('deezer.pagePlaylist', token,
        { playlist_id: playlist, nb: PAGE, start: from, tab: 0, lang: 'en' });
      const next = from + SONGS.data.length;
      return {
        songs: SONGS.data.map((it) => ({
          id: String(it.SNG_ID),
          // A remix's name is kept beside the title.
          title: it.VERSION ? `${it.SNG_TITLE} ${it.VERSION}` : it.SNG_TITLE,
          artist: it.ART_NAME,
          album: it.ALB_TITLE ?? null,
          seconds: Number(it.DURATION) || null,
        })),
        next: SONGS.data.length && next < SONGS.total ? next : null,
      };
    },
  };

  window.ciel = async (number, operation, variables) => {
    try {
      tell({ number, status: 200, body: await operations[operation](variables) });
    } catch (problem) {
      tell({ number, status: problem.status ?? 0, problem: problem.problem ?? String(problem) });
    }
  };
  tell({ ready: true });
})();
