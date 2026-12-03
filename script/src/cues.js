/*! cues v0.1.0 | Apache-2.0 | https://github.com/jcari-dev/cues */
(function (global) {
  'use strict';

  var FLUSH_MS = 5000;
  var MAX_BATCH = 50;
  var MAX_QUEUE = 500;
  var ACTION_WINDOW_MS = 2000;
  var MAX_WAIT_MS = 30000;
  // Longer text is cut before sending. The server cleans it.
  var MAX_TEXT = 200;
  var TOKEN = /^v1\.[\w-]+\.[\w-]+$/;
  var TAG = /^[a-z0-9][a-z0-9._-]{0,63}$/;
  var FIELD = /^(INPUT|SELECT|TEXTAREA)$/;
  var BUTTONS = 'button,a[href],summary,[role="button"],input[type="button"],input[type="submit"],input[type="reset"],input[type="image"]';
  var BUTTON_TYPE = /^(button|submit|reset|image)$/;
  var VALUE_ROLE = /^(combobox|radio|option|checkbox|switch|menuitemradio|menuitemcheckbox)$/;
  var HOLDS_VALUE = 'select,textarea,output,[contenteditable]:not([contenteditable="false"])';
  var CHOICE = /^(radio|checkbox)$/;

  function randomId(length) {
    var alphabet = 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789';
    var bytes = new Uint8Array(length);
    global.crypto.getRandomValues(bytes);
    var id = '';
    for (var i = 0; i < length; i++) id += alphabet[bytes[i] % alphabet.length];
    return id;
  }

  // The account a token names. Tokens are signed, not secret.
  function accountOf(token) {
    try {
      return atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')).split('\n')[0];
    } catch (e) {
      return null;
    }
  }

  // Numbers, batches and sends steps with retries. No DOM, so tests can run it alone.
  // options.transport: { post(url, body) -> Promise<status>, beacon(url, body) -> boolean }
  function createRecorder(options) {
    var endpoint = options.endpoint;
    var transport = options.transport;
    var now = options.now || Date.now;
    var setTimer = options.setTimer || setTimeout;
    var clearTimer = options.clearTimer || clearTimeout;
    var log = options.log || function () {};
    var renew = options.renew || function () {};
    var token = options.token;
    var visit = options.visit;
    var owner = accountOf(token);
    var n = 0;
    var queue = [];
    var timer = null;
    var wait = 0;
    var sending = false;
    var stopped = false;

    function schedule(delay) {
      if (timer === null) timer = setTimer(function () { timer = null; flush(); }, delay);
    }

    function push(step, urgent) {
      n += 1;
      step.n = n;
      step.id = randomId(10);
      step.t = now();
      queue = queue.concat(step).slice(-MAX_QUEUE);
      log('step', step);
      if (urgent && !wait) flush(); else schedule(FLUSH_MS);
    }

    function body(steps) {
      return JSON.stringify({ v: 1, token: token, visit: visit, steps: steps });
    }

    function flush(useBeacon) {
      if (timer !== null) { clearTimer(timer); timer = null; }
      if (stopped || !token || !queue.length) return;
      if (useBeacon) {
        // A beacon's answer is unknown, so the steps stay queued. The server ignores those it already has.
        for (var i = 0; i < queue.length; i += MAX_BATCH) transport.beacon(endpoint, body(queue.slice(i, i + MAX_BATCH)));
        schedule(wait || FLUSH_MS);
        return;
      }
      if (sending) return;
      var batch = queue.slice(0, MAX_BATCH);
      var used = token;
      sending = true;
      transport.post(endpoint, body(batch)).then(function (status) {
        sending = false;
        if (status === 401 && used === token) {
          stopped = true;
          log('Token refused or expired. Call cues.setToken(freshToken), or set data-token-url.');
          renew();
        } else if (status === 0 || status === 429 || status >= 500) {
          wait = Math.min(wait * 2 || 2000, MAX_WAIT_MS);
          log('No answer from Cues. Is this site in CUES_ALLOWED_ORIGINS? Trying again in ' + wait / 1000 + ' s.');
          if (timer !== null) { clearTimer(timer); timer = null; }
          schedule(wait);
        } else {
          if (status >= 400) log('Batch refused (' + status + '). Check for invalid tags.');
          wait = 0;
          if (status !== 401) queue = queue.filter(function (step) { return batch.indexOf(step) < 0; });
          if (queue.length) schedule(used === token ? FLUSH_MS : 0);
        }
      });
    }

    return {
      push: push,
      flush: flush,
      setToken: function (next) {
        var account = accountOf(next);
        // Another account signed in, or an unknown one signed out: drop its unsent steps, start a new visit.
        if (owner ? next && account !== owner : !next) { queue = []; n = 0; visit = randomId(16); }
        owner = account || owner;
        token = next;
        stopped = false;
        wait = 0;
        if (timer !== null) { clearTimer(timer); timer = null; }
        schedule(0);
      },
      visit: function () { return visit; },
      pending: function () { return queue.length; }
    };
  }

  /**
   * The button or link a click belongs to, when it is tagged or sits inside a tagged wrapper. A click
   * anywhere else in a wrapper is not recorded, so page text never is.
   */
  function clickTarget(element) {
    var owner = element && element.closest && element.closest('[data-cues]');
    var target = owner && element.closest(BUTTONS);
    if (target && owner.contains(target)) return target;
    // A tagged custom element is its own button, unless it wraps others.
    return owner && owner.tagName.indexOf('-') > 0 && !owner.querySelector(BUTTONS + ',input,select,textarea') ? owner : null;
  }

  function tagOf(element) {
    return String(element.closest('[data-cues]').getAttribute('data-cues')).toLowerCase();
  }

  /**
   * The text of a clicked button, unless that text can be an answer or page text: a custom element, a
   * button that shows the picked value, or one the customer can type in.
   */
  function clickLabel(target) {
    if (target.getAttribute('aria-label')) return target.getAttribute('aria-label');
    if (target.tagName === 'INPUT') return BUTTON_TYPE.test(target.type) ? target.value : null;
    return VALUE_ROLE.test(target.getAttribute('role')) || target.getAttribute('aria-haspopup') === 'listbox'
      || target.tagName.indexOf('-') > 0 || target.isContentEditable || target.querySelector(HOLDS_VALUE) ? null : target.innerText;
  }

  /**
   * The name of a changed field, never its value. A radio or checkbox is named by its fieldset's
   * legend, the question, since its own label is the answer. Other fields use aria-label or their
   * label, except a label around a select or textarea, whose text can hold the value.
   */
  function fieldLabel(field) {
    if (CHOICE.test(field.type)) {
      var fieldset = field.closest('fieldset');
      var legend = fieldset && fieldset.querySelector('legend');
      return legend ? legend.innerText : null;
    }
    if (field.getAttribute('aria-label')) return field.getAttribute('aria-label');
    var label = field.labels && field.labels[0];
    return label && !label.querySelector(HOLDS_VALUE) ? label.innerText : null;
  }

  function install() {
    if (global.cues && global.cues.track) return;
    var script = global.document.currentScript;
    var data = (script && script.dataset) || {};
    var debug = 'debug' in data;
    var log = debug ? function () { global.console.debug.apply(global.console, ['[cues]'].concat([].slice.call(arguments))); } : function () {};
    var api = { track: function () {}, setToken: function () {}, flush: function () {} };
    global.cues = api;

    // Cues is where the script came from, unless data-api says otherwise.
    var server = data.api || (script && script.src && new URL(script.src).origin);
    if (!server) {
      global.console.warn('[cues] Add data-api="https://your-cues-server" to the script tag.');
      return;
    }
    var nav = global.navigator;
    if (data.respectDnt !== 'false' && (nav.globalPrivacyControl === true || nav.doNotTrack === '1')) {
      log('The browser asks not to be tracked. Recording nothing.');
      return;
    }

    var endpoint = server.replace(/\/+$/, '') + '/v1/steps';
    var nativeFetch = global.fetch ? global.fetch.bind(global) : null;
    var recorder = createRecorder({
      endpoint: endpoint,
      token: data.token,
      renew: renew,
      visit: randomId(16),
      log: log,
      transport: {
        post: function (url, payload) {
          if (!nativeFetch) return Promise.resolve(0);
          return nativeFetch(url, {
            method: 'POST',
            body: payload,
            headers: { 'Content-Type': 'text/plain' },
            credentials: 'omit',
            keepalive: payload.length < 60000
          }).then(function (r) { return r.status; }, function () { return 0; });
        },
        beacon: function (url, payload) {
          return !!(nav.sendBeacon && nav.sendBeacon(url, new Blob([payload], { type: 'text/plain' })));
        }
      }
    });

    // Asks the app's own backend for a token, at most once every 30 seconds. An answer that comes after
    // the app set another token is ignored, and so is a sign-in page.
    var asked = 0;
    var tokens = 0;
    function renew() {
      if (!data.tokenUrl || !nativeFetch) return;
      var current = tokens;
      setTimeout(function () {
        if (current !== tokens) return;
        asked = Date.now();
        nativeFetch(data.tokenUrl, { credentials: 'same-origin', cache: 'no-store' }).then(function (response) {
          return response.ok ? response.text() : response.status >= 500 || response.status === 429 ? Promise.reject() : '';
        }).then(function (text) {
          text = text.trim();
          if (current === tokens && TOKEN.test(text)) api.setToken(text);
          else log('No token came from ' + data.tokenUrl);
        }, renew);
      }, Math.max(0, asked + MAX_WAIT_MS - Date.now()));
    }

    var lastPath = null;
    function view() {
      var path = global.location.pathname.slice(0, MAX_TEXT);
      if (path === lastPath) return;
      lastPath = path;
      recorder.push({ kind: 'view', name: path });
    }

    var lastAction = null;
    function action(tag, label, kind) {
      tag = String(tag || '');
      if (!TAG.test(tag)) {
        log('Ignored tag "' + tag + '": use lowercase letters, digits, ".", "_" or "-".');
        return;
      }
      label = label ? String(label).replace(/\s+/g, ' ').trim().slice(0, MAX_TEXT) : undefined;
      if (!kind) {
        // The window opens once the click's own handlers are done, so a confirm() does not use it up.
        var clicked = lastAction = { tag: tag, label: label, at: Infinity, visit: recorder.visit() };
        setTimeout(function () { clicked.at = Date.now(); }, 0);
      }
      recorder.push({ kind: kind || 'click', name: tag, label: label });
    }

    /** Whether a request goes to the app itself. Third parties, such as analytics, say nothing about a click. */
    function isOwn(url) {
      var host = new URL(url, global.location.href).hostname;
      function site(name) { return name.split('.').slice(-2).join('.'); }
      return site(host) === site(global.location.hostname) || (data.hosts || '').split(/[\s,]+/).indexOf(host) >= 0;
    }

    /** A request to the app that changes data, started within 2 seconds of a tagged click, belongs to that click. */
    function takeAction(input, init) {
      if (!lastAction || Date.now() - lastAction.at > ACTION_WINDOW_MS) return null;
      var method = String((init && init.method) || (input && input.method) || 'GET').toUpperCase();
      var url = (input && input.url) || String(input);
      try {
        if (method === 'GET' || method === 'HEAD' || !isOwn(url)) return null;
      } catch (e) {
        return null; // Not a valid address. The browser's own error follows.
      }
      if (lastAction.url && lastAction.url !== url) return null;
      var taken = lastAction;
      taken.url = url;
      lastAction = null;
      return taken;
    }

    function answered(click, status, req) {
      if (click.visit !== recorder.visit()) return;
      // An expired session is often renewed and the same request sent again: that answer counts too.
      if (status === 401 && !lastAction) {
        click.at = Date.now();
        lastAction = click;
      }
      recorder.push({ kind: 'response', name: click.tag, label: click.label, status: Math.min(status, 599), req: req || undefined }, status === 0 || status >= 400);
    }

    if (nativeFetch) {
      global.fetch = function (input, init) {
        var click = takeAction(input, init);
        var request = nativeFetch(input, init);
        return click ? request.then(function (response) {
          if (response.status) answered(click, response.status, response.headers && response.headers.get('x-request-id'));
          return response;
        }, function (error) {
          // A cancelled request says nothing about the server.
          if (error && /^(TypeError|TimeoutError)$/.test(error.name)) answered(click, 0);
          throw error;
        }) : request;
      };
    }

    // XMLHttpRequest (axios, jQuery) is linked the same way.
    var xhr = global.XMLHttpRequest && global.XMLHttpRequest.prototype;
    if (xhr) {
      var open = xhr.open;
      var send = xhr.send;
      xhr.open = function (method, url) {
        this.cuesRequest = { method: method, url: String(url) };
        return open.apply(this, arguments);
      };
      xhr.send = function () {
        var request = this;
        var sent = request.cuesRequest;
        var click = sent && takeAction(sent.url, sent);
        if (click) {
          // Once per send, so a reused request never answers for an earlier click.
          var aborted = false;
          request.addEventListener('abort', function () { aborted = true; }, { once: true });
          request.addEventListener('loadend', function () {
            if (!aborted && sent === request.cuesRequest) answered(click, request.status, request.getResponseHeader('x-request-id'));
          }, { once: true });
        }
        return send.apply(request, arguments);
      };
    }

    global.document.addEventListener('click', function (event) {
      var target = clickTarget(event.target);
      if (!target) return;
      action(tagOf(target), clickLabel(target));
    }, true);

    // A form field the customer changed: only that it changed, never the value.
    global.document.addEventListener('change', function (event) {
      var field = event.target;
      if (!field || !FIELD.test(field.tagName) || !field.closest('[data-cues]')) return;
      action(tagOf(field), fieldLabel(field), 'change');
    }, true);

    ['pushState', 'replaceState'].forEach(function (method) {
      var original = global.history[method];
      global.history[method] = function () {
        var result = original.apply(this, arguments);
        view();
        return result;
      };
    });
    global.addEventListener('popstate', view);
    global.addEventListener('pagehide', function () { recorder.flush(true); });
    global.document.addEventListener('visibilitychange', function () {
      if (global.document.visibilityState === 'hidden') recorder.flush(true);
    });

    api.track = function (tag, label) { action(tag, label); };
    api.setToken = function (token) {
      tokens += 1;
      var visit = recorder.visit();
      recorder.setToken(token);
      if (recorder.visit() === visit) return;
      lastAction = lastPath = null;
      view();
    };
    api.flush = function () { recorder.flush(); };
    if (!data.token) renew();
    view();
  }

  if (typeof module === 'object' && module.exports) {
    module.exports = {
      createRecorder: createRecorder,
      clickTarget: clickTarget, clickLabel: clickLabel, fieldLabel: fieldLabel
    };
  } else if (global.document) {
    install();
  }
})(typeof window !== 'undefined' ? window : globalThis);
