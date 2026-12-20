try {
  const saved = localStorage.getItem("my-expenz-ui-theme");
  if (saved === "light" || saved === "dark") {
    document.documentElement.dataset.theme = saved;
    const m = document.querySelector('meta[name="color-scheme"]');
    if (m) m.content = saved;
  }
} catch {}
