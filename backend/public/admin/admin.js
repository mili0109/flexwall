const $ = (s, root = document) => root.querySelector(s);
const state = { page: 1, categories: [], editing: null };

async function api(path, { method = 'GET', body } = {}) {
  const isForm = body instanceof FormData;
  const res = await fetch(`/api/admin${path}`, {
    method, body: isForm || !body ? body : JSON.stringify(body),
    headers: body && !isForm ? { 'content-type': 'application/json' } : {},
  });
  if (res.status === 401 && path !== '/login') { show(false); throw new Error('La sesión terminó. Vuelve a entrar.'); }
  if (res.status === 204) return null;
  const data = await res.json().catch(() => null);
  if (!res.ok) throw new Error(data?.error?.message ?? `Error ${res.status}`);
  return data;
}

function show(authenticated) { $('#login').hidden = authenticated; $('#app').hidden = !authenticated; }
let toastTimer;
function toast(text) { $('#toast').textContent = text; clearTimeout(toastTimer); toastTimer = setTimeout(() => { $('#toast').textContent = ''; }, 5000); }

/** Crea nodos con textContent: los datos del catálogo nunca se interpretan como HTML. */
function el(tag, props = {}, ...children) { const n = Object.assign(document.createElement(tag), props); n.append(...children); return n; }

async function run(button, task) {
  button.disabled = true;
  try { await task(); } catch (e) { toast(e.message); } finally { button.disabled = false; }
}

function card(item) {
  const action = (label, task, cls = '') => el('button', { textContent: label, className: cls, onclick: (e) => run(e.currentTarget, task) });
  const patch = (body, message) => async () => { await api(`/wallpapers/${item.id}`, { method: 'PATCH', body }); toast(message); await load(); };
  return el('article', { className: 'card' },
    el('img', { src: `/api/admin/wallpapers/${item.id}/thumbnail`, alt: '', loading: 'lazy' }),
    el('div', {},
      el('h2', { textContent: item.title }),
      el('p', { className: 'hint', textContent: `${item.published ? 'Publicado' : 'Borrador'}${item.featured ? ' · Destacado' : ''} · ${item.category?.name ?? 'Sin categoría'}` }),
      el('p', { className: 'hint', textContent: `${item.mimeType} · ${item.width}×${item.height} · ${item.downloads} descargas` }),
      el('p', { className: 'hint', textContent: `${item.author} · ${item.license}` }),
      el('div', { className: 'actions' },
        action('Editar', async () => openEditor(item)),
        item.published ? action('Despublicar', patch({ published: false }, 'Fondo retirado del catálogo.')) : action('Publicar', patch({ published: true }, 'Fondo publicado.')),
        action('Eliminar', async () => {
          if (!confirm(`¿Eliminar «${item.title}» y sus archivos? No se puede deshacer.`)) return;
          await api(`/wallpapers/${item.id}`, { method: 'DELETE' }); toast('Fondo eliminado.'); await load();
        }, 'danger'))));
}

async function load(page = 1) {
  const params = new URLSearchParams([...new FormData($('#filters'))].filter(([, v]) => v));
  params.set('page', page);
  const data = await api(`/wallpapers?${params}`);
  state.page = page;
  const cards = data.items.map(card);
  if (page > 1) $('#list').append(...cards);
  else $('#list').replaceChildren(...(cards.length ? cards : [el('p', { textContent: 'No hay fondos que mostrar.' })]));
  $('#more').hidden = !data.hasMore;
}

async function loadCategories() {
  state.categories = (await (await fetch('/api/v1/categories')).json()).items;
  const options = (label) => [el('option', { value: '', textContent: label }), ...state.categories.map((c) => el('option', { value: c.slug, textContent: c.name }))];
  $('#filters [name=category]').replaceChildren(...options('Todas las categorías'));
  $('#editor [name=category]').replaceChildren(...options('Sin categoría'));
  $('#categories ul').replaceChildren(...state.categories.map((c) => el('li', {}, c.name, el('button', {
    textContent: 'Eliminar', className: 'danger', onclick: (e) => run(e.currentTarget, async () => {
      if (!confirm(`¿Eliminar la categoría «${c.name}»? Sus fondos quedarán sin categoría.`)) return;
      await api(`/categories/${c.slug}`, { method: 'DELETE' }); await loadCategories(); await load();
    }),
  }))));
}

function openEditor(item) {
  state.editing = item;
  const form = $('#editor-form');
  form.reset();
  $('h2', form).textContent = item ? `Editar «${item.title}»` : 'Nuevo fondo';
  $('.error', form).textContent = '';
  $('#files').hidden = Boolean(item);
  form.media.required = !item;
  if (item) {
    for (const k of ['title', 'description', 'author', 'license', 'licenseUrl', 'attribution']) form[k].value = item[k] ?? '';
    form.category.value = item.category?.slug ?? '';
    form.tags.value = item.tags.join(', ');
    form.published.checked = item.published;
    form.featured.checked = item.featured;
  }
  $('#editor').showModal();
}

/** Mide el video y captura un fotograma en el navegador, así el servidor no necesita ffmpeg. */
async function readVideo(file) {
  const video = el('video', { muted: true, preload: 'auto', src: URL.createObjectURL(file) });
  const wait = (event) => new Promise((resolve, reject) => {
    video.addEventListener(event, resolve, { once: true });
    video.addEventListener('error', () => reject(new Error('El navegador no puede leer este video.')), { once: true });
  });
  try {
    await wait('loadeddata');
    const seeked = wait('seeked');
    video.currentTime = Math.min(1, video.duration / 2);
    await seeked;
    const canvas = el('canvas', { width: video.videoWidth, height: video.videoHeight });
    canvas.getContext('2d').drawImage(video, 0, 0);
    const thumbnail = await new Promise((r) => canvas.toBlob(r, 'image/jpeg', .9));
    return { width: video.videoWidth, height: video.videoHeight, durationMs: Math.round(video.duration * 1000), thumbnail };
  } finally { URL.revokeObjectURL(video.src); }
}

$('#editor-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = event.currentTarget;
  const button = event.submitter;
  $('.error', form).textContent = '';
  button.disabled = true;
  try {
    const values = Object.fromEntries(['title', 'description', 'category', 'tags', 'author', 'license', 'licenseUrl', 'attribution'].map((k) => [k, form[k].value]));
    values.published = form.published.checked;
    values.featured = form.featured.checked;
    if (state.editing) await api(`/wallpapers/${state.editing.id}`, { method: 'PATCH', body: values });
    else {
      const body = new FormData();
      const media = form.media.files[0];
      let thumbnail = form.thumbnail.files[0];
      if (media.type.startsWith('video/')) {
        const info = await readVideo(media);
        for (const k of ['width', 'height', 'durationMs']) if (Number.isFinite(info[k])) body.set(k, info[k]);
        thumbnail ??= info.thumbnail;
      }
      for (const [k, v] of Object.entries(values)) body.set(k, v);
      body.set('media', media);
      if (thumbnail) body.set('thumbnail', thumbnail, 'thumb.jpg');
      await api('/wallpapers', { method: 'POST', body });
    }
    $('#editor').close();
    toast('Cambios guardados.');
    await load();
  } catch (e) { $('.error', form).textContent = e.message; } finally { button.disabled = false; }
});

$('#login-form').addEventListener('submit', (event) => {
  event.preventDefault();
  const form = event.currentTarget;
  run(event.submitter, async () => { await api('/login', { method: 'POST', body: { password: form.password.value } }); form.reset(); await start(); });
});
$('#categories form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = event.currentTarget;
  const error = $('#categories .error');
  error.textContent = '';
  try { await api('/categories', { method: 'POST', body: { name: form.elements.name.value } }); form.reset(); await loadCategories(); } catch (e) { error.textContent = e.message; }
});
document.querySelectorAll('dialog button[value=cancel]').forEach((b) => b.addEventListener('click', () => b.closest('dialog').close()));
$('#new').addEventListener('click', () => openEditor(null));
$('#manage-categories').addEventListener('click', () => $('#categories').showModal());
$('#logout').addEventListener('click', (e) => run(e.currentTarget, async () => { await api('/logout', { method: 'POST' }); show(false); }));
$('#more').addEventListener('click', (e) => run(e.currentTarget, () => load(state.page + 1)));
let debounce;
$('#filters').addEventListener('input', () => { clearTimeout(debounce); debounce = setTimeout(() => load().catch((e) => toast(e.message)), 300); });
$('#filters').addEventListener('submit', (e) => e.preventDefault());

async function start() { await load(); await loadCategories(); show(true); }
start().catch(() => show(false));
