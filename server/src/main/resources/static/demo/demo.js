'use strict';

// Plays the part of an app that has Cues installed. The backend signs a token for the account and
// the page hands it to the script; the buttons carry data-cues tags and need no other wiring.
(function () {
  const STORAGE_KEY = 'cues-demo-account';
  const $ = (id) => document.getElementById(id);
  let account = null;

  async function startSession(reuse) {
    const saved = reuse ? localStorage.getItem(STORAGE_KEY) : null;
    const query = saved ? `?account=${encodeURIComponent(saved)}` : '';
    const response = await fetch(`/demo/api/session${query}`, { headers: { Accept: 'application/json' } });
    if (!response.ok) throw new Error('The demo backend did not answer.');
    const session = await response.json();
    account = session.account;
    localStorage.setItem(STORAGE_KEY, account);
    window.cues?.setToken(session.token);
    $('account').textContent = account;
    $('account-2').textContent = account;
    $('console').href = `/support/?account=${encodeURIComponent(account)}`;
  }

  function showOutcome(text, tone) {
    $('outcome').textContent = text;
    $('outcome').dataset.tone = tone;
    $('outcome').hidden = false;
  }

  function reset() {
    $('survey').hidden = true;
    $('confirm').hidden = true;
    $('actions').hidden = false;
    $('outcome').hidden = true;
    $('plan-state').textContent = 'Active';
    delete $('plan-state').dataset.state;
  }

  $('cancel').addEventListener('click', () => {
    $('actions').hidden = true;
    $('survey').hidden = false;
    $('outcome').hidden = true;
  });

  $('survey-submit').addEventListener('click', () => {
    $('survey').hidden = true;
    $('confirm').hidden = false;
  });

  $('confirm-no').addEventListener('click', reset);

  $('keep').addEventListener('click', () => showOutcome('Your Plus plan stays active.', 'ok'));

  $('confirm-yes').addEventListener('click', async () => {
    const button = $('confirm-yes');
    button.disabled = true;
    const fail = document.querySelector('input[name="mode"]:checked').value === 'fail';
    try {
      const response = await fetch('/demo/api/cancel', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ account, fail })
      });
      $('confirm').hidden = true;
      $('actions').hidden = false;
      if (response.ok) {
        $('plan-state').textContent = 'Cancelled';
        $('plan-state').dataset.state = 'cancelled';
        showOutcome('Your subscription is cancelled. You will not be charged again.', 'ok');
      } else {
        showOutcome('Something went wrong. Please try again later.', 'fail');
      }
    } catch {
      showOutcome('Could not reach the server.', 'fail');
    } finally {
      button.disabled = false;
      window.cues?.flush();
    }
  });

  $('new-account').addEventListener('click', () => {
    window.cues?.flush();
    reset();
    startSession(false).catch((error) => showOutcome(error.message, 'fail'));
  });

  startSession(true).catch((error) => showOutcome(error.message, 'fail'));
})();
