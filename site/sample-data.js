'use strict';

// Sample data for the console preview. Journeys use the same shape a company would write in its
// journey file: each step names a data-cues tag (or a server event) and what it means in plain words.
window.cuesSample = {
  journeys: {
    cancel: {
      name: 'Cancel subscription',
      steps: [
        { tag: 'cancel-subscription', says: 'Started cancelling' },
        { tag: 'cancel-confirm', says: 'Confirmed the cancellation' },
        { server: 'cancellation-saved', says: 'Cancellation saved' }
      ]
    },
    card: {
      name: 'Update payment card',
      steps: [
        { tag: 'card-edit', says: 'Opened the card form' },
        { tag: 'card-save', says: 'Saved the new card' },
        { server: 'card-updated', says: 'Card updated' }
      ]
    },
    upgrade: {
      name: 'Change plan',
      steps: [
        { tag: 'plan-change', says: 'Picked a new plan' },
        { tag: 'plan-confirm', says: 'Confirmed the change' },
        { server: 'plan-changed', says: 'Plan changed' }
      ]
    }
  },

  pages: {
    '/account': 'Account overview',
    '/account/plan': 'Subscription settings',
    '/account/billing': 'Billing',
    '/help': 'Help center'
  },

  alerts: [
    {
      account: '4812',
      title: 'Confirm cancellation is failing',
      detail: '37 customers since 2:10 PM, 12% of attempts. Server error 500.',
      tone: 'fail'
    },
    {
      account: '2291',
      title: 'Card saves are not reaching the server',
      detail: '18 customers today stopped at step 2 of 3.',
      tone: 'warn'
    }
  ],

  accounts: {
    '4812': {
      name: 'Plus plan',
      since: 'Customer since March 2024',
      steps: [
        { at: '2026-11-18T14:10:02', kind: 'view', name: '/account/billing' },
        { at: '2026-11-18T14:10:09', kind: 'click', name: 'card-edit', label: 'Update card' },
        { at: '2026-11-18T14:11:40', kind: 'view', name: '/help' },
        { at: '2026-11-20T19:53:50', kind: 'view', name: '/account/plan' },
        { at: '2026-11-20T19:54:02', kind: 'click', name: 'cancel-subscription', label: 'Cancel subscription' },
        { at: '2026-11-20T19:54:09', kind: 'click', name: 'cancel-confirm', label: 'Confirm cancellation' },
        { at: '2026-11-20T19:54:10', kind: 'response', name: 'cancel-confirm', status: 500, req: 'req_75a6d1f2' },
        { at: '2026-11-20T19:56:31', kind: 'click', name: 'cancel-subscription', label: 'Cancel subscription' },
        { at: '2026-11-20T19:56:36', kind: 'click', name: 'cancel-confirm', label: 'Confirm cancellation' },
        { at: '2026-11-20T19:56:36', kind: 'event', source: 'server', name: 'cancellation-saved', req: 'req_cdf95b0f' },
        { at: '2026-11-20T19:56:37', kind: 'response', name: 'cancel-confirm', status: 200, req: 'req_cdf95b0f' }
      ]
    },
    '2291': {
      name: 'Basic plan',
      since: 'Customer since July 2025',
      steps: [
        { at: '2026-11-29T09:02:11', kind: 'view', name: '/account/billing' },
        { at: '2026-11-29T09:02:15', kind: 'click', name: 'card-edit', label: 'Update card' },
        { at: '2026-11-29T09:03:02', kind: 'click', name: 'card-save', label: 'Save card' },
        { at: '2026-11-29T09:03:12', kind: 'response', name: 'card-save', status: 0 },
        { at: '2026-11-29T09:03:20', kind: 'click', name: 'card-save', label: 'Save card' },
        { at: '2026-11-29T09:03:30', kind: 'response', name: 'card-save', status: 0 }
      ]
    },
    '7350': {
      name: 'Family plan',
      since: 'Customer since January 2023',
      steps: [
        { at: '2026-11-27T18:20:00', kind: 'view', name: '/account/plan' },
        { at: '2026-11-27T18:20:14', kind: 'click', name: 'plan-change', label: 'Switch to Family' },
        { at: '2026-11-27T18:20:21', kind: 'click', name: 'plan-confirm', label: 'Confirm change' },
        { at: '2026-11-27T18:20:21', kind: 'event', source: 'server', name: 'plan-changed', req: 'req_19be04c7' },
        { at: '2026-11-27T18:20:22', kind: 'response', name: 'plan-confirm', status: 200, req: 'req_19be04c7' }
      ]
    },
    '3377': {
      name: 'Plus plan',
      since: 'Customer since October 2025',
      steps: [
        { at: '2026-11-26T11:41:00', kind: 'view', name: '/account/plan' },
        { at: '2026-11-26T11:41:06', kind: 'click', name: 'cancel-subscription', label: 'Cancel subscription' },
        { at: '2026-11-26T11:41:07', kind: 'gap', missing: 2 },
        { at: '2026-11-26T11:41:30', kind: 'view', name: '/account' }
      ]
    }
  }
};
