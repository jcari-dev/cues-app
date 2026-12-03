'use strict';

// An opt-in tour of the console: an email asks why a cancelled plan was charged, the rep looks
// up the account, opens the attempt that never finished and replies. It starts only from its
// button, then plays on by itself with time to read each step. Next skips ahead; Back shows an
// earlier step and waits for Next. A click anywhere else ends it.
// Links with an account in the address (console.html?account=demo-4812) skip the tour.
(function () {
  if (location.search || window.top !== window) return;
  const $ = (id) => document.getElementById(id);
  const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
  const cursor = document.createElement('div');
  cursor.className = 'tour-cursor';
  cursor.innerHTML = '<svg viewBox="0 0 24 24" width="26" height="26"><path d="M4 2.5 L4 19.5 L8.6 15.2 L11.6 21.8 L14.6 20.4 L11.7 14 L18 14 Z" fill="#111827" stroke="#ffffff" stroke-width="1.6" stroke-linejoin="round"/></svg>';
  const box = document.createElement('div');
  box.className = 'tour-box';
  box.innerHTML = '<p role="status"></p><div class="tour-nav"><span></span>'
    + '<button type="button">Back</button><button type="button">Next</button></div>';
  const [text] = box.getElementsByTagName('p');
  const [count] = box.getElementsByTagName('span');
  const [back, next] = box.getElementsByTagName('button');
  const start = document.createElement('button');
  start.type = 'button';
  start.className = 'tour-start';
  start.textContent = '▶ Watch the tour';
  document.body.append(start);

  async function aim(node) {
    const still = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    node.scrollIntoView({ block: 'center', behavior: still ? 'auto' : 'smooth' });
    await sleep(500); // Until the scroll has settled.
    const r = node.getBoundingClientRect();
    cursor.style.transform = `translate(${Math.round(r.left + Math.min(r.width * 0.5, 60))}px, ${Math.round(r.top + r.height * 0.5)}px)`;
    await sleep(800);
  }

  const steps = [
    {
      says: 'An email arrives: “I cancelled my plan. Why was I charged $14.99?” The rep looks up the account.',
      at: () => $('account'),
      run: async () => {
        const input = $('account');
        await aim(input);
        input.value = '';
        for (const digit of 'demo-4812') {
          input.value += digit;
          await sleep(90);
          if (!box.isConnected) return;
        }
        $('lookup').requestSubmit();
        await sleep(600);
      }
    },
    { says: 'One sentence says what happened.', at: () => $('verdict') },
    {
      says: 'They sent the exit survey, and the final Confirm was not recorded. Ten days later the plan renewed.',
      at: () => document.querySelector('.story')
    },
    {
      says: 'The rep replies: “You answered our exit survey, but we have no record of the final Confirm step, and the plan renewed. '
        + 'I’ve cancelled it now and refunded the $14.99.”',
      at: () => document.querySelector('.story')
    }
  ];
  let shown = -1;
  let reached = -1;
  let timer;

  async function show(i) {
    clearTimeout(timer);
    const since = Date.now();
    shown = i;
    text.textContent = steps[i].says;
    count.textContent = `${i + 1} of ${steps.length}`;
    next.textContent = i === steps.length - 1 ? 'Done' : 'Next';
    back.disabled = i === 0;
    if (i > reached) {
      reached = i;
      next.disabled = true;
      await (steps[i].run || (() => aim(steps[i].at())))();
      if (!box.isConnected) return;
      next.disabled = false;
    } else {
      aim(steps[i].at());
    }
    // Plays on by itself from the newest step, with time to read; after Back it waits for Next.
    if (shown === i && i === reached && i < steps.length - 1) {
      timer = setTimeout(() => show(i + 1), Math.max(800, Math.max(3000, steps[i].says.length * 40) - (Date.now() - since)));
    }
  }

  function stop() {
    clearTimeout(timer);
    cursor.remove();
    box.remove();
  }

  back.addEventListener('click', () => show(shown - 1));
  next.addEventListener('click', () => (shown === steps.length - 1 ? stop() : show(shown + 1)));
  document.addEventListener('pointerdown', (event) => {
    if (event.isTrusted && box.isConnected && !box.contains(event.target)) stop();
  }, { capture: true });
  start.addEventListener('click', () => {
    start.remove();
    document.body.append(cursor, box);
    show(0);
  });
})();
