/*! cues v1.0.0 | Apache-2.0 | https://github.com/jcari-dev/cues */
(function (global) {
  'use strict';

  var VERSION = '1.0.0';
  var FLUSH_MS = 5000;
  var MAX_BATCH = 50;
  var MAX_QUEUE = 500;
  var ACTION_WINDOW_MS = 2000;
  var RETRY_MS = [2000, 4000, 8000];
  var MIN_DIGITS = 6;
  var TAG = /^[a-z0-9][a-z0-9._-]{0,63}$/;
  var FIELD = /^(INPUT|SELECT|TEXTAREA)$/;
  var BUTTON_TYPE = /^(button|submit|reset|image)$/;
  var EDITABLE = '[contenteditable]:not([contenteditable="false"])';
  var CHOICE = /^(radio|checkbox)$/;
  var UUID = /[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/i;
  var CONTROL = /[\u0000-\u001f\u007f]/g;

  function countDigits(text) {
    var digits = text.match(/\d/g);
    return digits ? digits.length : 0;
  }

  function truncate(text, max) {
    var chars = Array.from(text);
    return chars.length > max ? chars.slice(0, max).join('').trim() : text;
  }

  /** Keeps only the path and masks segments that look personal. Mirrors the server's Sanitizer. */
  function cleanPath(raw) {
    var path = String(raw == null ? '' : raw).replace(CONTROL, '').split(/[?#]/)[0];
    var out = path.split('/').filter(function (segment) {
      return segment.trim() !== '';
    }).map(function (segment) {
      var lower = segment.trim().toLowerCase();
      if (lower.indexOf('@') >= 0 || lower.indexOf('%40') >= 0) return ':email';
      if (UUID.test(segment)) return ':id';
      if (countDigits(segment) >= MIN_DIGITS) return ':num';
      return segment.trim();
    });
    return out.length ? truncate('/' + out.join('/'), 200) : '/';
  }

  /** Cleans button text: no emails, no long numbers, at most 80 characters. */
  function cleanLabel(raw) {
    if (raw == null) return undefined;
    var text = String(raw).replace(CONTROL, ' ').replace(/\s+/g, ' ').trim()
      .replace(/[^\s@]+@[^\s@]+/g, '[email]')
      .replace(/\d[\d .-]*\d/g, function (run) {
        return countDigits(run) >= MIN_DIGITS ? '[number]' : run;
      });
    text = truncate(text, 80);
    return text === '' ? undefined : text;
  }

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
    var token = options.token;
    var visit = options.visit;
    var owner = accountOf(token);
    var n = 0;
    var queue = [];
    var timer = null;
    var attempt = 0;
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
      queue.push(step);
      if (queue.length > MAX_QUEUE) queue.splice(0, queue.length - MAX_QUEUE);
      log('step', step);
      if (urgent) flush(); else schedule(FLUSH_MS);
    }

    function body(steps) {
      return JSON.stringify({ v: 1, token: token, visit: visit, steps: steps });
    }

    function flush(useBeacon) {
      if (timer !== null) { clearTimer(timer); timer = null; }
      if (stopped || !token || !queue.length) return;
      if (useBeacon) {
        while (queue.length && transport.beacon(endpoint, body(queue.slice(0, MAX_BATCH)))) {
          queue.splice(0, MAX_BATCH);
        }
        return;
      }
      if (sending) return;
      var batch = queue.slice(0, MAX_BATCH);
      var from = queue;
      sending = true;
      transport.post(endpoint, body(batch)).then(function (status) {
        sending = false;
        if (from === queue) handle(status, batch.length); else flush();
      });
    }

    function handle(status, count) {
      if (status === 401) {
        stopped = true;
        log('Token refused or expired. Call cues.setToken(freshToken).');
        return;
      }
      if (status === 403) {
        stopped = true;
        log("Site not allowed. Add it to the Cues server's CUES_ALLOWED_ORIGINS.");
        return;
      }
      if (status === 0 || status === 429 || status >= 500) {
        if (attempt < RETRY_MS.length) {
          schedule(RETRY_MS[attempt]);
          attempt += 1;
          return;
        }
        log('Cues server unreachable. Dropped ' + count + ' steps; they show as a gap.');
      } else if (status >= 400) {
        log('Batch refused (' + status + '). Check for invalid tags.');
      }
      attempt = 0;
      queue.splice(0, count);
      if (queue.length) schedule(FLUSH_MS);
    }

    return {
      push: push,
      flush: flush,
      setToken: function (next) {
        var account = accountOf(next);
        // Another account signed in: drop the old one's unsent steps, start a new visit.
        if (owner && next && account !== owner) { queue = []; n = 0; visit = randomId(16); }
        owner = account || owner;
        token = next;
        stopped = false;
        attempt = 0;
        if (timer !== null) { clearTimer(timer); timer = null; }
        schedule(0);
      },
      pending: function () { return queue.length; }
    };
  }

  /**
   * The tagged element a click belongs to. A field that takes input is left to the change listener,
   * and a label is skipped because its text can be the answer.
   */
  function clickTarget(element) {
    var target = element && element.closest && element.closest('[data-cues]');
    return target && target.tagName !== 'LABEL'
      && !(FIELD.test(target.tagName) && !BUTTON_TYPE.test(target.type)) ? target : null;
  }

  /** The visible text of a clicked element, unless the customer can type in it. */
  function clickLabel(target) {
    if (target.getAttribute('aria-label')) return target.getAttribute('aria-label');
    if (target.tagName === 'INPUT') return target.value;
    return target.isContentEditable || target.querySelector(EDITABLE) ? null : target.innerText;
  }

  /**
   * The name of a changed field, never its value. Label text is skipped because it can hold the
   * answer (a radio's "Too expensive") or user data. A radio or checkbox is named by its
   * fieldset's legend, the question; other fields by aria-label.
   */
  function fieldLabel(field) {
    if (!CHOICE.test(field.type)) return field.getAttribute('aria-label');
    var fieldset = field.closest('fieldset');
    var legend = fieldset && fieldset.querySelector('legend');
    return legend ? legend.innerText : null;
  }

  function install() {
    var script = global.document.currentScript;
    var data = (script && script.dataset) || {};
    var debug = 'debug' in data;
    var log = debug ? function () { global.console.debug.apply(global.console, ['[cues]'].concat([].slice.call(arguments))); } : function () {};
    var api = { version: VERSION, track: function () {}, setToken: function () {}, flush: function () {} };
    global.cues = api;

    if (!data.api) {
      global.console.warn('[cues] Add data-api="https://your-cues-server" to the script tag.');
      return;
    }
    var nav = global.navigator;
    if (data.respectDnt !== 'false' && (nav.globalPrivacyControl === true || nav.doNotTrack === '1')) {
      log('The browser asks not to be tracked. Recording nothing.');
      return;
    }

    var endpoint = data.api.replace(/\/+$/, '') + '/v1/steps';
    var nativeFetch = global.fetch ? global.fetch.bind(global) : null;
    var recorder = createRecorder({
      endpoint: endpoint,
      token: data.token,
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

    var lastPath = null;
    function view() {
      var path = cleanPath(global.location.pathname);
      if (path === lastPath) return;
      lastPath = path;
      recorder.push({ kind: 'view', name: path });
    }

    var lastAction = null;
    function action(tag, label, kind) {
      if (!TAG.test(tag)) {
        log('Ignored tag "' + tag + '": use lowercase letters, digits, ".", "_" or "-".');
        return;
      }
      if (!kind) lastAction = { tag: tag, at: Date.now() };
      recorder.push({ kind: kind || 'click', name: tag, label: cleanLabel(label) });
    }

    /** A request started within 2 seconds of a tagged click, that changes data, belongs to that click. */
    function takeAction(input, init) {
      if (!lastAction || Date.now() - lastAction.at > ACTION_WINDOW_MS) return null;
      var method = String((init && init.method) || (input && input.method) || 'GET').toUpperCase();
      if (method === 'GET' || method === 'HEAD') return null;
      var url = typeof input === 'string' ? input : (input && input.url) || String(input);
      if (url.indexOf(endpoint) === 0) return null;
      var tag = lastAction.tag;
      lastAction = null;
      return tag;
    }

    function answered(tag, status, req) {
      recorder.push({ kind: 'response', name: tag, status: status, req: req || undefined }, status === 0 || status >= 400);
    }

    if (nativeFetch) {
      global.fetch = function (input, init) {
        var tag = takeAction(input, init);
        var request = nativeFetch(input, init);
        if (tag) {
          request.then(function (r) { answered(tag, r.status, r.headers.get('x-request-id')); },
            function (e) { if (!e || e.name !== 'AbortError') answered(tag, 0); });
        }
        return request;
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
        var tag = request.cuesRequest && takeAction(request.cuesRequest.url, request.cuesRequest);
        if (tag) {
          // Once per send, so a reused request never answers for an earlier click. A cancelled
          // request says nothing about the server.
          var aborted = false;
          request.addEventListener('abort', function () { aborted = true; }, { once: true });
          request.addEventListener('loadend', function () {
            if (!aborted) answered(tag, request.status, request.getResponseHeader('x-request-id'));
          }, { once: true });
        }
        return send.apply(request, arguments);
      };
    }

    global.document.addEventListener('click', function (event) {
      var target = clickTarget(event.target);
      if (!target) return;
      action(String(target.getAttribute('data-cues')).toLowerCase(),
        clickLabel(target));
    }, true);

    // A tagged form field the customer changed: only that it changed, never the value.
    global.document.addEventListener('change', function (event) {
      var field = event.target;
      if (!field || !FIELD.test(field.tagName) || !field.hasAttribute('data-cues')) return;
      action(String(field.getAttribute('data-cues')).toLowerCase(), fieldLabel(field), 'change');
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
    api.setToken = recorder.setToken;
    api.flush = function () { recorder.flush(); };
    view();
  }

  if (typeof module === 'object' && module.exports) {
    module.exports = {
      VERSION: VERSION, cleanPath: cleanPath, cleanLabel: cleanLabel, createRecorder: createRecorder,
      clickTarget: clickTarget, clickLabel: clickLabel, fieldLabel: fieldLabel
    };
  } else if (global.document) {
    install();
  }
})(typeof window !== 'undefined' ? window : globalThis);
