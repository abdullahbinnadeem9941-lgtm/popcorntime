// Injected into the in-app login page (WebLoginView) to make it usable with a TV remote.
// - D-pad arrows move focus to the nearest control in that direction. WebView sends them
//   to the page as ArrowUp/Down/Left/Right, and a web page doesn't move focus on its own.
// - A focus ring you can see from the sofa.
// - Google and Apple sign-in are hidden: Google refuses to sign in inside a WebView, so the
//   page offers email, which works.
(function () {
  if (window.__popcornTvNav) return;
  window.__popcornTvNav = true;

  var style = document.createElement("style");
  style.textContent =
    'button[name="provider"]{display:none!important}' +
    ":focus{outline:3px solid #E5484D!important;outline-offset:3px!important;" +
    "box-shadow:0 0 0 7px rgba(229,72,77,.35)!important}";
  (document.head || document.documentElement).appendChild(style);

  var FOCUSABLE =
    'a[href],button:not([disabled]),input:not([disabled]):not([type="hidden"]),' +
    'select:not([disabled]),textarea:not([disabled]),[tabindex]:not([tabindex="-1"]),[contenteditable="true"]';
  var DIRECTIONS = { ArrowUp: [0, -1], ArrowDown: [0, 1], ArrowLeft: [-1, 0], ArrowRight: [1, 0] };

  function shown(el) {
    var r = el.getBoundingClientRect();
    if (r.width < 1 || r.height < 1) return false;
    var s = getComputedStyle(el);
    return s.visibility !== "hidden" && s.display !== "none";
  }

  function controls() {
    return Array.prototype.filter.call(document.querySelectorAll(FOCUSABLE), shown);
  }

  function isTextField(el) {
    if (el.tagName === "TEXTAREA" || el.isContentEditable) return true;
    return el.tagName === "INPUT" && /^(text|email|password|search|tel|url|number|)$/.test(el.type || "");
  }

  function focusOn(el) {
    el.focus({ preventScroll: true });
    el.scrollIntoView({ block: "nearest", inline: "nearest" });
  }

  // Where focus starts on a page: its first empty text field, else its first control,
  // looking in the main content before the header.
  function preferred(list) {
    var main = document.querySelector("main");
    var inMain = main ? list.filter(function (el) { return main.contains(el); }) : [];
    var field = inMain.concat(list).filter(function (el) { return isTextField(el) && !el.value; })[0];
    return field || inMain[0] || list[0];
  }

  // The nearest control in direction d from the current one. Controls fully past the current
  // one's edge win; if there are none, anything ahead of its centre will do.
  function nearest(current, d, list) {
    var a = current.getBoundingClientRect();
    var ax = a.left + a.width / 2, ay = a.top + a.height / 2;
    var best = null, bestScore = Infinity, loose = null, looseScore = Infinity;
    list.forEach(function (el) {
      if (el === current || el.contains(current) || current.contains(el)) return;
      var r = el.getBoundingClientRect();
      var dx = r.left + r.width / 2 - ax, dy = r.top + r.height / 2 - ay;
      var ahead = dx * d[0] + dy * d[1];
      if (ahead <= 0) return;
      var score = ahead + 2 * Math.abs(d[0] ? dy : dx);
      var past = d[0] > 0 ? r.left >= a.right - 1 : d[0] < 0 ? r.right <= a.left + 1 : d[1] > 0 ? r.top >= a.bottom - 1 : r.bottom <= a.top + 1;
      if (past && score < bestScore) { best = el; bestScore = score; }
      if (score < looseScore) { loose = el; looseScore = score; }
    });
    return best || loose;
  }

  document.addEventListener("keydown", function (event) {
    var d = DIRECTIONS[event.key];
    if (!d || event.defaultPrevented || event.altKey || event.ctrlKey || event.metaKey) return;
    var current = document.activeElement;
    if (current === document.body || current === document.documentElement) current = null;
    // Left and right move the caret inside a text field until it reaches either end.
    if (current && isTextField(current) && d[0] !== 0) {
      try {
        var at = current.selectionStart, length = (current.value || "").length;
        if (at !== null && ((d[0] < 0 && at > 0) || (d[0] > 0 && at < length))) return;
      } catch (e) { /* Inputs like email have no caret API: navigate. */ }
    }
    var list = controls();
    if (!list.length) return;
    var next = current && list.indexOf(current) >= 0 ? nearest(current, d, list) : preferred(list);
    if (next) {
      event.preventDefault();
      focusOn(next);
    }
  }, true);

  // The page renders after it loads, and moves between steps without reloading. On each new
  // page, focus its starting control once it's there, so the ring shows.
  var tries = 0, page = null;
  function focusFirst() {
    var list = controls();
    if (list.length) focusOn(preferred(list));
    else if (++tries < 20) setTimeout(focusFirst, 250);
  }
  setInterval(function () {
    if (location.href === page) return;
    page = location.href;
    tries = 0;
    setTimeout(focusFirst, 300);
  }, 250);
})();
