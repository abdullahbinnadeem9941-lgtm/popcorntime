// Injected into the in-app login page (WebLoginView) to make it usable with a TV remote.
// - D-pad arrows move focus to the nearest control in that direction. WebView sends them
//   to the page as ArrowUp/Down/Left/Right, and a web page doesn't move focus on its own.
// - A focus ring you can see from the sofa.
// - Google and Apple sign-in are hidden: Google refuses to sign in inside a WebView, so the
//   page offers email, which works, and goes straight to the email step.
// - Signup and Login links keep the app's login challenge (window.__popcornTvLoginChallenge),
//   so signing up comes back to the app.
(function () {
  if (window.__popcornTvNav) return;
  window.__popcornTvNav = true;

  var style = document.createElement("style");
  style.textContent =
    'button[name="provider"]{display:none!important}' +
    ":focus{outline:3px solid #E5484D!important;outline-offset:3px!important;" +
    "box-shadow:0 0 0 7px rgba(229,72,77,.35)!important}" +
    // The one-time code's boxes are drawn over an invisible field: ring the boxes instead.
    "[data-input-otp-container]:focus-within{outline:3px solid #E5484D!important;" +
    "outline-offset:6px!important;border-radius:8px}";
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

  // A wrong one-time code stays in its boxes with an error under them, and there was no way
  // to type it again from a remote. Once the code is complete, if the page shows something new
  // without moving on (the error), empty the code and focus it for another try.
  function codeField() {
    return document.querySelector('input[data-input-otp], input[autocomplete="one-time-code"], input[name="code"]');
  }

  function setValue(field, value) {
    // The page is a React form: set the value the way typing does, so it sees it.
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set.call(field, value);
    field.dispatchEvent(new Event("input", { bubbles: true }));
    field.dispatchEvent(new Event("change", { bubbles: true }));
  }

  // After a wrong code the site disables the code field for good ("go back to get a new
  // code"). Do that for the person: back to the email step with the app's login challenge,
  // send the same email again (it's in the page), and say so on the new code step.
  function resendCode() {
    var email = document.querySelector('input[name="identifier"]');
    if (!email || !email.value) return false;
    try {
      sessionStorage.setItem("popcornTvResend", email.value);
      sessionStorage.setItem("popcornTvResendNotice", email.value);
      sessionStorage.removeItem("popcornTvEmailStep");
    } catch (e) { return false; }
    var challenge = window.__popcornTvLoginChallenge;
    if (challenge) {
      location.assign("/login?login_challenge=" + encodeURIComponent(challenge));
    } else {
      var back = document.querySelector('a[href="/login"]');
      if (!back) return false;
      back.click();
    }
    return true;
  }

  function showNotice(text) {
    var notice = document.getElementById("popcorn-tv-notice");
    if (!notice) {
      notice = document.createElement("div");
      notice.id = "popcorn-tv-notice";
      notice.setAttribute("role", "status");
      notice.style.cssText = "position:fixed;top:16px;left:50%;transform:translateX(-50%);z-index:2147483647;" +
        "background:#E5484D;color:#fff;padding:12px 20px;border-radius:8px;font:600 18px/1.4 sans-serif;max-width:80%;text-align:center";
      document.body.appendChild(notice);
    }
    notice.textContent = text;
  }

  // From the phone (PhoneEntryServer): the email or the code, typed there and filled in here.
  window.__popcornTvFill = function (kind, value) {
    var path = location.pathname.replace(/\/+$/, "");
    var code = codeField();
    if (kind === "code") {
      if (!code || code.disabled) return "not-code-step";
      setValue(code, value);
      return "ok";
    }
    var email = document.querySelector('input[name="identifier"]:not([type="hidden"])');
    var send = document.querySelector('button[name="method"][value="code"]');
    if (path === "/login/email" && email && send && !code) {
      setValue(email, value);
      send.click();
      return "ok";
    }
    // Anywhere else (the first step, or a code step for another email): start the email step
    // again with this one, the way a wrong code does.
    try {
      sessionStorage.setItem("popcornTvResend", value);
      sessionStorage.removeItem("popcornTvEmailStep");
    } catch (e) { return "no-storage"; }
    var challenge = window.__popcornTvLoginChallenge;
    if (challenge) location.assign("/login?login_challenge=" + encodeURIComponent(challenge));
    else if (path === "/login") autoStep();
    return "ok";
  };

  var disabledSince = 0;
  var sentCode = null;
  setInterval(function () {
    var field = codeField();
    var resent = null;
    try { resent = sessionStorage.getItem("popcornTvResendNotice"); } catch (e) { /* none */ }
    if (field && !field.disabled && resent) {
      var text = (window.__popcornTvText && window.__popcornTvText.codeResent) || "";
      if (text) showNotice(text.replace("%1$s", resent));
      try { sessionStorage.removeItem("popcornTvResendNotice"); } catch (e) { /* shown once anyway */ }
    }
    if (field && field.disabled) {
      if (!disabledSince) disabledSince = Date.now();
      // A right code moves on within a moment; a wrong one leaves the field disabled.
      if (Date.now() - disabledSince > 2000) { disabledSince = 0; resendCode(); }
      return;
    }
    disabledSince = 0;
    var length = field && (field.maxLength > 0 ? field.maxLength : 6);
    if (!field || field.value.length < length) { sentCode = null; return; }
    var text = (document.querySelector("main") || document.body).innerText;
    if (!sentCode) { sentCode = { page: location.href, text: text, at: Date.now() }; return; }
    if (location.href === sentCode.page && text !== sentCode.text && Date.now() - sentCode.at > 800) {
      sentCode = null;
      setValue(field, "");
      if (!field.disabled) focusOn(field);
    }
  }, 400);

  // The login page's Signup link (and the signup page's Login link) drop Hydra's login
  // challenge, so finishing there would land on the website instead of coming back to the
  // app. With the challenge, the site carries on with the app's sign-in.
  document.addEventListener("click", function (event) {
    var challenge = window.__popcornTvLoginChallenge;
    var link = challenge && event.target.closest && event.target.closest("a[href]");
    if (!link) return;
    var target;
    try { target = new URL(link.getAttribute("href"), location.href); } catch (e) { return; }
    var path = target.pathname.replace(/\/+$/, "");
    if (target.host !== location.host || (path !== "/signup" && path !== "/login")) return;
    if (target.searchParams.get("login_challenge") || target.searchParams.get("flow")) return;
    event.preventDefault();
    event.stopPropagation();
    location.assign(path + "?login_challenge=" + encodeURIComponent(challenge));
  }, true);

  // Once per sign-in (sessionStorage survives the page loads in between), so "Other Login
  // options" and Signup stay reachable afterwards.
  function once(key) {
    try {
      if (sessionStorage.getItem(key)) return false;
      sessionStorage.setItem(key, "1");
    } catch (e) { /* No storage: do it anyway. */ }
    return true;
  }

  // Moves the page on by itself where there's only one thing to do. True if it did.
  function autoStep() {
    var path = location.pathname.replace(/\/+$/, "");
    if (path === "/login") {
      var link = document.querySelector('a[href^="/login/email"]');
      if (link && once("popcornTvEmailStep")) { link.click(); return true; }
    }
    // Sending a new code after a wrong one: fill in the same email and send it.
    var resend = null;
    try { resend = sessionStorage.getItem("popcornTvResend"); } catch (e) { /* no resend */ }
    if (resend && path === "/login/email") {
      var field = document.querySelector('input[name="identifier"]:not([type="hidden"])');
      var send = document.querySelector('button[name="method"][value="code"]');
      if (field && send && !field.value) {
        try {
          sessionStorage.removeItem("popcornTvResend");
        } catch (e) { return false; }
        setValue(field, resend);
        send.click();
        return true;
      }
    }
    return false;
  }

  // The page renders after it loads, and moves between steps without reloading. On each new
  // page, focus its starting control once it's there, so the ring shows.
  var tries = 0, page = null;
  function focusFirst() {
    if (autoStep()) return; // The next page gets its own turn.
    // The email step draws its button before its field: wait for the field.
    var waiting = /\/email\/?$/.test(location.pathname) && !document.querySelector('input[name="identifier"]');
    var list = controls();
    if (list.length && !waiting) return focusOn(preferred(list));
    if (++tries < 20) return void setTimeout(focusFirst, 250);
    if (list.length) focusOn(preferred(list)); // Waited long enough: focus what there is.
  }
  setInterval(function () {
    if (location.href === page) return;
    page = location.href;
    tries = 0;
    setTimeout(focusFirst, 300);
  }, 250);
})();
