// Lit ce qui suit le « # » du lien et prépare le bouton qui ouvre l'application.
// Rien n'est envoyé : tout se passe dans le navigateur.
(function () {
  var p = new URLSearchParams(location.hash.slice(1).replace(/\+/g, '%2B'));
  var source = p.get('source') || '';
  var url = p.get('url') || '';
  var name = (p.get('name') || '').slice(0, 200);
  if (!/^[A-Z0-9_]{1,80}$/.test(source) || !url) {
    document.getElementById('titre').textContent = 'Lien incomplet';
    document.getElementById('aide').textContent = 'Il manque une partie de ce lien. Demandez à la personne de le partager de nouveau.';
    return;
  }
  if (name) {
    document.getElementById('titre').textContent = name;
    document.title = name + ' – Yomea';
  }
  var open = document.getElementById('ouvrir');
  open.href = 'yomea://manga?source=' + source + '&name=' + encodeURIComponent(name) + '&url=' + encodeURIComponent(url);
  open.hidden = false;
  document.getElementById('aide').textContent = 'Cette lecture a été partagée depuis Yomea. Touchez le bouton pour l’ouvrir dans l’application.';
})();
