window.recorded = {
 "zone": "America/New_York",
 "accounts/demo-4812/record": "ACTIVITY RECORD\nAccount: demo-4812\nPeriod: Nov 4, 2026 to Dec 3, 2026 (America/New_York)\nExported: Dec 3, 2026, 2:41:35 AM by admin\n\nSUMMARY\nCancel subscription: stopped after “Submit”.\nClicked “Submit” on Nov 21 at 2:00:29 PM, then nothing more was recorded.\n\nSEAL\nIntact. 6 steps checked when this record was exported; none was changed, removed or reordered.\n\nTIMELINE (America/New_York)\nNov 21, 2026, 2:00:00 PM | Customer's browser | Opened /account/plan\nNov 21, 2026, 2:00:12 PM | Customer's browser | Clicked \"Cancel subscription\" (cancel-subscription)\nNov 21, 2026, 2:00:21 PM | Customer's browser | Changed the field \"Sorry to see you go. Why are you leaving?\" (cancel-subscription), value not recorded\nNov 21, 2026, 2:00:29 PM | Customer's browser | Clicked \"Submit\" (cancel-subscription)\nDec 1, 2026, 2:00:29 PM | Company server | Recorded renewal-charged, amount: 14.99 USD, request req_9c41\n\nABOUT THIS RECORD\nBrowser steps are reported by the customer's browser and cover only the parts of the site the company tagged. Server steps are reported by the company's server. Nothing the customer typed or saw on screen is recorded. Browser steps can be lost, for example to an ad blocker or a dropped connection; lost steps appear as gaps. Browser times come from the customer's device, or from the server when the two differed by more than 5 minutes, such as a wrong clock or a late delivery. Each step is chained with SHA-256 when it is stored, so a later edit, removal or reordering breaks the seal.\n",
 "accounts/demo-4812/trail": {
  "account": "demo-4812",
  "from": "2026-11-04T05:00:00Z",
  "to": "2026-12-04T05:00:00Z",
  "summary": {
   "tone": "unclear",
   "title": "Cancel subscription: stopped after “Submit”.",
   "detail": "Clicked “Submit” on Nov 21 at 2:00:29 PM, then nothing more was recorded.",
   "facts": [
    {
     "label": "Tagged actions",
     "value": "2",
     "state": "yes"
    },
    {
     "label": "Server errors",
     "value": "None",
     "state": "yes"
    },
    {
     "label": "Missing steps",
     "value": "None",
     "state": "yes"
    }
   ],
   "ticket": "Account demo-4812: Cancel subscription: stopped after “Submit”. Clicked “Submit” on Nov 21 at 2:00:29 PM, then nothing more was recorded. Evidence chain intact."
  },
  "chain": {
   "intact": true,
   "checked": 7,
   "brokenAt": null,
   "problem": null
  },
  "hold": null,
  "journeys": [
   {
    "journey": "cancel-subscription",
    "name": "Cancel subscription",
    "outcome": "abandoned",
    "title": "Cancel subscription: stopped after “Submit”.",
    "tone": "unclear",
    "startedAt": "2026-11-21T19:00:12Z",
    "endedAt": "2026-11-21T19:00:29Z",
    "missing": 0,
    "seqs": [
     2,
     3,
     4
    ],
    "beats": [
     {
      "says": "Clicked “Cancel subscription”",
      "state": "done",
      "server": false,
      "at": "2026-11-21T19:00:12Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Changed “Sorry to see you go. Why are you leaving?”",
      "state": "done",
      "server": false,
      "at": "2026-11-21T19:00:21Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Clicked “Submit”",
      "state": "done",
      "server": false,
      "at": "2026-11-21T19:00:29Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Saved by the server",
      "state": "todo",
      "server": true,
      "at": null,
      "requestId": null,
      "note": null
     }
    ]
   }
  ],
  "entries": [
   {
    "type": "step",
    "seq": 1,
    "kind": "view",
    "source": "browser",
    "name": "/account/plan",
    "label": null,
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-21T19:00:00Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 2,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Cancel subscription",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-21T19:00:12Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 3,
    "kind": "change",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Sorry to see you go. Why are you leaving?",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-21T19:00:21Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 4,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Submit",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-21T19:00:29Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 5,
    "kind": "event",
    "source": "server",
    "name": "renewal-charged",
    "label": null,
    "status": null,
    "requestId": "req_9c41",
    "detail": {
     "amount": "14.99 USD"
    },
    "at": "2026-12-01T19:00:29Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 6,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Viewed this trail",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.129850Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 7,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Downloaded the record",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.155034Z",
    "missing": null,
    "problem": false
   }
  ]
 },
 "accounts/demo-2291/record": "ACTIVITY RECORD\nAccount: demo-2291\nPeriod: Nov 4, 2026 to Dec 3, 2026 (America/New_York)\nExported: Dec 3, 2026, 2:41:35 AM by admin\n\nSUMMARY\nCancel subscription: accepted, but no save was recorded.\nClicked “Confirm cancellation” on Dec 1 at 3:00:12 PM: the server accepted it (request req_c3e0). 1 step is missing from this trail, so part of it is unknown.\n\nSEAL\nIntact. 4 steps checked when this record was exported; none was changed, removed or reordered.\n\nTIMELINE (America/New_York)\nDec 1, 2026, 3:00:00 PM | Customer's browser | Opened /account/plan\nDec 1, 2026, 3:00:00 PM | Cues | 1 step missing\nDec 1, 2026, 3:00:12 PM | Customer's browser | Clicked \"Confirm cancellation\" (cancel-subscription)\nDec 1, 2026, 3:00:13 PM | Customer's browser | Server accepted it with 200 to \"Confirm cancellation\" (cancel-subscription), request req_c3e0\n\nABOUT THIS RECORD\nBrowser steps are reported by the customer's browser and cover only the parts of the site the company tagged. Server steps are reported by the company's server. Nothing the customer typed or saw on screen is recorded. Browser steps can be lost, for example to an ad blocker or a dropped connection; lost steps appear as gaps. Browser times come from the customer's device, or from the server when the two differed by more than 5 minutes, such as a wrong clock or a late delivery. Each step is chained with SHA-256 when it is stored, so a later edit, removal or reordering breaks the seal.\n",
 "accounts/demo-2291/trail": {
  "account": "demo-2291",
  "from": "2026-11-04T05:00:00Z",
  "to": "2026-12-04T05:00:00Z",
  "summary": {
   "tone": "unclear",
   "title": "Cancel subscription: accepted, but no save was recorded.",
   "detail": "Clicked “Confirm cancellation” on Dec 1 at 3:00:12 PM: the server accepted it (request req_c3e0). 1 step is missing from this trail, so part of it is unknown.",
   "facts": [
    {
     "label": "Tagged actions",
     "value": "1",
     "state": "yes"
    },
    {
     "label": "Server errors",
     "value": "None",
     "state": "yes"
    },
    {
     "label": "Missing steps",
     "value": "1",
     "state": "partly"
    }
   ],
   "ticket": "Account demo-2291: Cancel subscription: accepted, but no save was recorded. Clicked “Confirm cancellation” on Dec 1 at 3:00:12 PM: the server accepted it (request req_c3e0). 1 step is missing from this trail, so part of it is unknown. Evidence chain intact."
  },
  "chain": {
   "intact": true,
   "checked": 5,
   "brokenAt": null,
   "problem": null
  },
  "hold": null,
  "journeys": [
   {
    "journey": "cancel-subscription",
    "name": "Cancel subscription",
    "outcome": "not-saved",
    "title": "Cancel subscription: accepted, but no save was recorded.",
    "tone": "unclear",
    "startedAt": "2026-12-01T20:00:12Z",
    "endedAt": "2026-12-01T20:00:13Z",
    "missing": 0,
    "seqs": [
     2,
     3
    ],
    "beats": [
     {
      "says": "Clicked “Confirm cancellation”",
      "state": "done",
      "server": false,
      "at": "2026-12-01T20:00:12Z",
      "requestId": "req_c3e0",
      "note": "the server accepted it"
     },
     {
      "says": "Saved by the server",
      "state": "todo",
      "server": true,
      "at": null,
      "requestId": null,
      "note": null
     }
    ]
   }
  ],
  "entries": [
   {
    "type": "step",
    "seq": 1,
    "kind": "view",
    "source": "browser",
    "name": "/account/plan",
    "label": null,
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-01T20:00:00Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "gap",
    "seq": null,
    "kind": "gap",
    "source": "system",
    "name": "Recording gap",
    "label": null,
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-01T20:00:00Z",
    "missing": 1,
    "problem": true
   },
   {
    "type": "step",
    "seq": 2,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Confirm cancellation",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-01T20:00:12Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 3,
    "kind": "response",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Confirm cancellation",
    "status": 200,
    "requestId": "req_c3e0",
    "detail": {},
    "at": "2026-12-01T20:00:13Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 4,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Viewed this trail",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.282963Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 5,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Downloaded the record",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.291055Z",
    "missing": null,
    "problem": false
   }
  ]
 },
 "accounts/demo-7350/record": "ACTIVITY RECORD\nAccount: demo-7350\nPeriod: Nov 4, 2026 to Dec 3, 2026 (America/New_York)\nExported: Dec 3, 2026, 2:41:35 AM by admin\n\nSUMMARY\nCancel subscription: completed.\nClicked “Confirm cancellation” on Nov 24 at 6:00:38 AM: the server accepted it (request req_51c7). Saved by the server on Nov 24 at 6:00:39 AM (request req_51c7).\n\nSEAL\nIntact. 9 steps checked when this record was exported; none was changed, removed or reordered.\n\nTIMELINE (America/New_York)\nNov 24, 2026, 6:00:00 AM | Customer's browser | Opened /account/plan\nNov 24, 2026, 6:00:18 AM | Customer's browser | Clicked \"Cancel subscription\" (cancel-subscription)\nNov 24, 2026, 6:00:25 AM | Customer's browser | Changed the field \"Sorry to see you go. Why are you leaving?\" (cancel-subscription), value not recorded\nNov 24, 2026, 6:00:34 AM | Customer's browser | Clicked \"Submit\" (cancel-subscription)\nNov 24, 2026, 6:00:38 AM | Customer's browser | Clicked \"Confirm cancellation\" (cancel-subscription)\nNov 24, 2026, 6:00:38 AM | Customer's browser | Server accepted it with 200 to \"Confirm cancellation\" (cancel-subscription), request req_51c7\nNov 24, 2026, 6:00:39 AM | Company server | Recorded cancel-subscription, ends: end of billing period, request req_51c7\nNov 26, 2026, 6:00:39 AM | Company server | Recorded renewal-skipped, reason: subscription cancelled\n\nABOUT THIS RECORD\nBrowser steps are reported by the customer's browser and cover only the parts of the site the company tagged. Server steps are reported by the company's server. Nothing the customer typed or saw on screen is recorded. Browser steps can be lost, for example to an ad blocker or a dropped connection; lost steps appear as gaps. Browser times come from the customer's device, or from the server when the two differed by more than 5 minutes, such as a wrong clock or a late delivery. Each step is chained with SHA-256 when it is stored, so a later edit, removal or reordering breaks the seal.\n",
 "accounts/demo-7350/trail": {
  "account": "demo-7350",
  "from": "2026-11-04T05:00:00Z",
  "to": "2026-12-04T05:00:00Z",
  "summary": {
   "tone": "ok",
   "title": "Cancel subscription: completed.",
   "detail": "Clicked “Confirm cancellation” on Nov 24 at 6:00:38 AM: the server accepted it (request req_51c7). Saved by the server on Nov 24 at 6:00:39 AM (request req_51c7).",
   "facts": [
    {
     "label": "Tagged actions",
     "value": "3",
     "state": "yes"
    },
    {
     "label": "Server errors",
     "value": "None",
     "state": "yes"
    },
    {
     "label": "Missing steps",
     "value": "None",
     "state": "yes"
    }
   ],
   "ticket": "Account demo-7350: Cancel subscription: completed. Clicked “Confirm cancellation” on Nov 24 at 6:00:38 AM: the server accepted it (request req_51c7). Saved by the server on Nov 24 at 6:00:39 AM (request req_51c7). Evidence chain intact."
  },
  "chain": {
   "intact": true,
   "checked": 10,
   "brokenAt": null,
   "problem": null
  },
  "hold": null,
  "journeys": [
   {
    "journey": "cancel-subscription",
    "name": "Cancel subscription",
    "outcome": "completed",
    "title": "Cancel subscription: completed.",
    "tone": "ok",
    "startedAt": "2026-11-24T11:00:18Z",
    "endedAt": "2026-11-24T11:00:38Z",
    "missing": 0,
    "seqs": [
     2,
     3,
     4,
     5,
     6,
     7
    ],
    "beats": [
     {
      "says": "Clicked “Cancel subscription”",
      "state": "done",
      "server": false,
      "at": "2026-11-24T11:00:18Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Changed “Sorry to see you go. Why are you leaving?”",
      "state": "done",
      "server": false,
      "at": "2026-11-24T11:00:25Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Clicked “Submit”",
      "state": "done",
      "server": false,
      "at": "2026-11-24T11:00:34Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Clicked “Confirm cancellation”",
      "state": "done",
      "server": false,
      "at": "2026-11-24T11:00:38Z",
      "requestId": "req_51c7",
      "note": "the server accepted it"
     },
     {
      "says": "Saved by the server",
      "state": "done",
      "server": true,
      "at": "2026-11-24T11:00:39Z",
      "requestId": "req_51c7",
      "note": null
     }
    ]
   }
  ],
  "entries": [
   {
    "type": "step",
    "seq": 1,
    "kind": "view",
    "source": "browser",
    "name": "/account/plan",
    "label": null,
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-24T11:00:00Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 2,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Cancel subscription",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-24T11:00:18Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 3,
    "kind": "change",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Sorry to see you go. Why are you leaving?",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-24T11:00:25Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 4,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Submit",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-24T11:00:34Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 5,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Confirm cancellation",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-24T11:00:38Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 6,
    "kind": "response",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Confirm cancellation",
    "status": 200,
    "requestId": "req_51c7",
    "detail": {},
    "at": "2026-11-24T11:00:38Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 7,
    "kind": "event",
    "source": "server",
    "name": "cancel-subscription",
    "label": null,
    "status": null,
    "requestId": "req_51c7",
    "detail": {
     "ends": "end of billing period"
    },
    "at": "2026-11-24T11:00:39Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 8,
    "kind": "event",
    "source": "server",
    "name": "renewal-skipped",
    "label": null,
    "status": null,
    "requestId": null,
    "detail": {
     "reason": "subscription cancelled"
    },
    "at": "2026-11-26T11:00:39Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 9,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Viewed this trail",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.395454Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 10,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Downloaded the record",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.404946Z",
    "missing": null,
    "problem": false
   }
  ]
 },
 "accounts/demo-3377/record": "ACTIVITY RECORD\nAccount: demo-3377\nPeriod: Nov 4, 2026 to Dec 3, 2026 (America/New_York)\nExported: Dec 3, 2026, 2:41:35 AM by admin\n\nSUMMARY\nCancel subscription: failed at “Confirm cancellation”.\nClicked “Confirm cancellation” on Dec 2 at 10:00:18 AM: the server failed with error 500 (request req_8f2a).\n\nSEAL\nIntact. 7 steps checked when this record was exported; none was changed, removed or reordered.\n\nTIMELINE (America/New_York)\nDec 2, 2026, 10:00:00 AM | Customer's browser | Opened /account/plan\nDec 2, 2026, 10:00:06 AM | Customer's browser | Clicked \"Cancel subscription\" (cancel-subscription)\nDec 2, 2026, 10:00:10 AM | Customer's browser | Changed the field \"Sorry to see you go. Why are you leaving?\" (cancel-subscription), value not recorded\nDec 2, 2026, 10:00:13 AM | Customer's browser | Clicked \"Submit\" (cancel-subscription)\nDec 2, 2026, 10:00:18 AM | Customer's browser | Clicked \"Confirm cancellation\" (cancel-subscription)\nDec 2, 2026, 10:00:19 AM | Customer's browser | Server failed with error 500 to \"Confirm cancellation\" (cancel-subscription), request req_8f2a\n\nABOUT THIS RECORD\nBrowser steps are reported by the customer's browser and cover only the parts of the site the company tagged. Server steps are reported by the company's server. Nothing the customer typed or saw on screen is recorded. Browser steps can be lost, for example to an ad blocker or a dropped connection; lost steps appear as gaps. Browser times come from the customer's device, or from the server when the two differed by more than 5 minutes, such as a wrong clock or a late delivery. Each step is chained with SHA-256 when it is stored, so a later edit, removal or reordering breaks the seal.\n",
 "accounts/demo-3377/trail": {
  "account": "demo-3377",
  "from": "2026-11-04T05:00:00Z",
  "to": "2026-12-04T05:00:00Z",
  "summary": {
   "tone": "fail",
   "title": "Cancel subscription: failed at “Confirm cancellation”.",
   "detail": "Clicked “Confirm cancellation” on Dec 2 at 10:00:18 AM: the server failed with error 500 (request req_8f2a).",
   "facts": [
    {
     "label": "Tagged actions",
     "value": "3",
     "state": "yes"
    },
    {
     "label": "Server errors",
     "value": "1",
     "state": "no"
    },
    {
     "label": "Missing steps",
     "value": "None",
     "state": "yes"
    }
   ],
   "ticket": "Account demo-3377: Cancel subscription: failed at “Confirm cancellation”. Clicked “Confirm cancellation” on Dec 2 at 10:00:18 AM: the server failed with error 500 (request req_8f2a). Evidence chain intact."
  },
  "chain": {
   "intact": true,
   "checked": 8,
   "brokenAt": null,
   "problem": null
  },
  "hold": null,
  "journeys": [
   {
    "journey": "cancel-subscription",
    "name": "Cancel subscription",
    "outcome": "failed",
    "title": "Cancel subscription: failed at “Confirm cancellation”.",
    "tone": "fail",
    "startedAt": "2026-12-02T15:00:06Z",
    "endedAt": "2026-12-02T15:00:19Z",
    "missing": 0,
    "seqs": [
     2,
     3,
     4,
     5,
     6
    ],
    "beats": [
     {
      "says": "Clicked “Cancel subscription”",
      "state": "done",
      "server": false,
      "at": "2026-12-02T15:00:06Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Changed “Sorry to see you go. Why are you leaving?”",
      "state": "done",
      "server": false,
      "at": "2026-12-02T15:00:10Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Clicked “Submit”",
      "state": "done",
      "server": false,
      "at": "2026-12-02T15:00:13Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Clicked “Confirm cancellation”",
      "state": "failed",
      "server": false,
      "at": "2026-12-02T15:00:18Z",
      "requestId": "req_8f2a",
      "note": "the server failed with error 500"
     },
     {
      "says": "Saved by the server",
      "state": "todo",
      "server": true,
      "at": null,
      "requestId": null,
      "note": null
     }
    ]
   }
  ],
  "entries": [
   {
    "type": "step",
    "seq": 1,
    "kind": "view",
    "source": "browser",
    "name": "/account/plan",
    "label": null,
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-02T15:00:00Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 2,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Cancel subscription",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-02T15:00:06Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 3,
    "kind": "change",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Sorry to see you go. Why are you leaving?",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-02T15:00:10Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 4,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Submit",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-02T15:00:13Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 5,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Confirm cancellation",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-02T15:00:18Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 6,
    "kind": "response",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Confirm cancellation",
    "status": 500,
    "requestId": "req_8f2a",
    "detail": {},
    "at": "2026-12-02T15:00:19Z",
    "missing": null,
    "problem": true
   },
   {
    "type": "step",
    "seq": 7,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Viewed this trail",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.508824Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 8,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Downloaded the record",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.517135Z",
    "missing": null,
    "problem": false
   }
  ]
 },
 "edited/accounts/demo-4812/record": "ACTIVITY RECORD\nAccount: demo-4812\nPeriod: Nov 4, 2026 to Dec 3, 2026 (America/New_York)\nExported: Dec 3, 2026, 2:41:36 AM by admin\n\nSUMMARY\nThis trail failed its integrity check.\nStep 2 was changed after it was recorded. Do not rely on this trail until it is investigated.\n\nSEAL\nBroken. Step 2 was changed after it was recorded.\n\nTIMELINE (America/New_York)\nNov 21, 2026, 2:00:00 PM | Customer's browser | Opened /account/plan\nNov 21, 2026, 2:00:12 PM | Customer's browser | Clicked \"Keep my plan\" (cancel-subscription)\nNov 21, 2026, 2:00:21 PM | Customer's browser | Changed the field \"Sorry to see you go. Why are you leaving?\" (cancel-subscription), value not recorded\nNov 21, 2026, 2:00:29 PM | Customer's browser | Clicked \"Submit\" (cancel-subscription)\nDec 1, 2026, 2:00:29 PM | Company server | Recorded renewal-charged, amount: 14.99 USD, request req_9c41\n\nABOUT THIS RECORD\nBrowser steps are reported by the customer's browser and cover only the parts of the site the company tagged. Server steps are reported by the company's server. Nothing the customer typed or saw on screen is recorded. Browser steps can be lost, for example to an ad blocker or a dropped connection; lost steps appear as gaps. Browser times come from the customer's device, or from the server when the two differed by more than 5 minutes, such as a wrong clock or a late delivery. Each step is chained with SHA-256 when it is stored, so a later edit, removal or reordering breaks the seal.\n",
 "edited/accounts/demo-4812/trail": {
  "account": "demo-4812",
  "from": "2026-11-04T05:00:00Z",
  "to": "2026-12-04T05:00:00Z",
  "summary": {
   "tone": "fail",
   "title": "This trail failed its integrity check.",
   "detail": "Step 2 was changed after it was recorded. Do not rely on this trail until it is investigated.",
   "facts": [
    {
     "label": "Tagged actions",
     "value": "2",
     "state": "yes"
    },
    {
     "label": "Server errors",
     "value": "None",
     "state": "yes"
    },
    {
     "label": "Missing steps",
     "value": "None",
     "state": "yes"
    }
   ],
   "ticket": "Account demo-4812: This trail failed its integrity check. Step 2 was changed after it was recorded. Do not rely on this trail until it is investigated. Evidence chain BROKEN."
  },
  "chain": {
   "intact": false,
   "checked": 1,
   "brokenAt": 2,
   "problem": "Step 2 was changed after it was recorded."
  },
  "hold": null,
  "journeys": [
   {
    "journey": "cancel-subscription",
    "name": "Cancel subscription",
    "outcome": "abandoned",
    "title": "Cancel subscription: stopped after “Submit”.",
    "tone": "unclear",
    "startedAt": "2026-11-21T19:00:12Z",
    "endedAt": "2026-11-21T19:00:29Z",
    "missing": 0,
    "seqs": [
     2,
     3,
     4
    ],
    "beats": [
     {
      "says": "Clicked “Keep my plan”",
      "state": "done",
      "server": false,
      "at": "2026-11-21T19:00:12Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Changed “Sorry to see you go. Why are you leaving?”",
      "state": "done",
      "server": false,
      "at": "2026-11-21T19:00:21Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Clicked “Submit”",
      "state": "done",
      "server": false,
      "at": "2026-11-21T19:00:29Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Saved by the server",
      "state": "todo",
      "server": true,
      "at": null,
      "requestId": null,
      "note": null
     }
    ]
   }
  ],
  "entries": [
   {
    "type": "step",
    "seq": 1,
    "kind": "view",
    "source": "browser",
    "name": "/account/plan",
    "label": null,
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-21T19:00:00Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 2,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Keep my plan",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-21T19:00:12Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 3,
    "kind": "change",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Sorry to see you go. Why are you leaving?",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-21T19:00:21Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 4,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Submit",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-21T19:00:29Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 5,
    "kind": "event",
    "source": "server",
    "name": "renewal-charged",
    "label": null,
    "status": null,
    "requestId": "req_9c41",
    "detail": {
     "amount": "14.99 USD"
    },
    "at": "2026-12-01T19:00:29Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 6,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Viewed this trail",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.129850Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 7,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Downloaded the record",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.155034Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 8,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Downloaded the record",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:36.041859Z",
    "missing": null,
    "problem": false
   }
  ]
 },
 "edited/accounts/demo-2291/record": "ACTIVITY RECORD\nAccount: demo-2291\nPeriod: Nov 4, 2026 to Dec 3, 2026 (America/New_York)\nExported: Dec 3, 2026, 2:41:36 AM by admin\n\nSUMMARY\nThis trail failed its integrity check.\nStep 2 was changed after it was recorded. Do not rely on this trail until it is investigated.\n\nSEAL\nBroken. Step 2 was changed after it was recorded.\n\nTIMELINE (America/New_York)\nDec 1, 2026, 3:00:00 PM | Customer's browser | Opened /account/plan\nDec 1, 2026, 3:00:00 PM | Cues | 1 step missing\nDec 1, 2026, 3:00:12 PM | Customer's browser | Clicked \"Keep my plan\" (cancel-subscription)\nDec 1, 2026, 3:00:13 PM | Customer's browser | Server accepted it with 200 to \"Confirm cancellation\" (cancel-subscription), request req_c3e0\n\nABOUT THIS RECORD\nBrowser steps are reported by the customer's browser and cover only the parts of the site the company tagged. Server steps are reported by the company's server. Nothing the customer typed or saw on screen is recorded. Browser steps can be lost, for example to an ad blocker or a dropped connection; lost steps appear as gaps. Browser times come from the customer's device, or from the server when the two differed by more than 5 minutes, such as a wrong clock or a late delivery. Each step is chained with SHA-256 when it is stored, so a later edit, removal or reordering breaks the seal.\n",
 "edited/accounts/demo-2291/trail": {
  "account": "demo-2291",
  "from": "2026-11-04T05:00:00Z",
  "to": "2026-12-04T05:00:00Z",
  "summary": {
   "tone": "fail",
   "title": "This trail failed its integrity check.",
   "detail": "Step 2 was changed after it was recorded. Do not rely on this trail until it is investigated.",
   "facts": [
    {
     "label": "Tagged actions",
     "value": "1",
     "state": "yes"
    },
    {
     "label": "Server errors",
     "value": "None",
     "state": "yes"
    },
    {
     "label": "Missing steps",
     "value": "1",
     "state": "partly"
    }
   ],
   "ticket": "Account demo-2291: This trail failed its integrity check. Step 2 was changed after it was recorded. Do not rely on this trail until it is investigated. Evidence chain BROKEN."
  },
  "chain": {
   "intact": false,
   "checked": 1,
   "brokenAt": 2,
   "problem": "Step 2 was changed after it was recorded."
  },
  "hold": null,
  "journeys": [
   {
    "journey": "cancel-subscription",
    "name": "Cancel subscription",
    "outcome": "not-saved",
    "title": "Cancel subscription: accepted, but no save was recorded.",
    "tone": "unclear",
    "startedAt": "2026-12-01T20:00:12Z",
    "endedAt": "2026-12-01T20:00:13Z",
    "missing": 0,
    "seqs": [
     2,
     3
    ],
    "beats": [
     {
      "says": "Clicked “Keep my plan”",
      "state": "done",
      "server": false,
      "at": "2026-12-01T20:00:12Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "An answer to “Confirm cancellation”, whose click was not recorded",
      "state": "done",
      "server": false,
      "at": "2026-12-01T20:00:13Z",
      "requestId": "req_c3e0",
      "note": "the server accepted it"
     },
     {
      "says": "Saved by the server",
      "state": "todo",
      "server": true,
      "at": null,
      "requestId": null,
      "note": null
     }
    ]
   }
  ],
  "entries": [
   {
    "type": "step",
    "seq": 1,
    "kind": "view",
    "source": "browser",
    "name": "/account/plan",
    "label": null,
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-01T20:00:00Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "gap",
    "seq": null,
    "kind": "gap",
    "source": "system",
    "name": "Recording gap",
    "label": null,
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-01T20:00:00Z",
    "missing": 1,
    "problem": true
   },
   {
    "type": "step",
    "seq": 2,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Keep my plan",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-01T20:00:12Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 3,
    "kind": "response",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Confirm cancellation",
    "status": 200,
    "requestId": "req_c3e0",
    "detail": {},
    "at": "2026-12-01T20:00:13Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 4,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Viewed this trail",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.282963Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 5,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Downloaded the record",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.291055Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 6,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Downloaded the record",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:36.150271Z",
    "missing": null,
    "problem": false
   }
  ]
 },
 "edited/accounts/demo-7350/record": "ACTIVITY RECORD\nAccount: demo-7350\nPeriod: Nov 4, 2026 to Dec 3, 2026 (America/New_York)\nExported: Dec 3, 2026, 2:41:36 AM by admin\n\nSUMMARY\nThis trail failed its integrity check.\nStep 2 was changed after it was recorded. Do not rely on this trail until it is investigated.\n\nSEAL\nBroken. Step 2 was changed after it was recorded.\n\nTIMELINE (America/New_York)\nNov 24, 2026, 6:00:00 AM | Customer's browser | Opened /account/plan\nNov 24, 2026, 6:00:18 AM | Customer's browser | Clicked \"Keep my plan\" (cancel-subscription)\nNov 24, 2026, 6:00:25 AM | Customer's browser | Changed the field \"Sorry to see you go. Why are you leaving?\" (cancel-subscription), value not recorded\nNov 24, 2026, 6:00:34 AM | Customer's browser | Clicked \"Submit\" (cancel-subscription)\nNov 24, 2026, 6:00:38 AM | Customer's browser | Clicked \"Confirm cancellation\" (cancel-subscription)\nNov 24, 2026, 6:00:38 AM | Customer's browser | Server accepted it with 200 to \"Confirm cancellation\" (cancel-subscription), request req_51c7\nNov 24, 2026, 6:00:39 AM | Company server | Recorded cancel-subscription, ends: end of billing period, request req_51c7\nNov 26, 2026, 6:00:39 AM | Company server | Recorded renewal-skipped, reason: subscription cancelled\n\nABOUT THIS RECORD\nBrowser steps are reported by the customer's browser and cover only the parts of the site the company tagged. Server steps are reported by the company's server. Nothing the customer typed or saw on screen is recorded. Browser steps can be lost, for example to an ad blocker or a dropped connection; lost steps appear as gaps. Browser times come from the customer's device, or from the server when the two differed by more than 5 minutes, such as a wrong clock or a late delivery. Each step is chained with SHA-256 when it is stored, so a later edit, removal or reordering breaks the seal.\n",
 "edited/accounts/demo-7350/trail": {
  "account": "demo-7350",
  "from": "2026-11-04T05:00:00Z",
  "to": "2026-12-04T05:00:00Z",
  "summary": {
   "tone": "fail",
   "title": "This trail failed its integrity check.",
   "detail": "Step 2 was changed after it was recorded. Do not rely on this trail until it is investigated.",
   "facts": [
    {
     "label": "Tagged actions",
     "value": "3",
     "state": "yes"
    },
    {
     "label": "Server errors",
     "value": "None",
     "state": "yes"
    },
    {
     "label": "Missing steps",
     "value": "None",
     "state": "yes"
    }
   ],
   "ticket": "Account demo-7350: This trail failed its integrity check. Step 2 was changed after it was recorded. Do not rely on this trail until it is investigated. Evidence chain BROKEN."
  },
  "chain": {
   "intact": false,
   "checked": 1,
   "brokenAt": 2,
   "problem": "Step 2 was changed after it was recorded."
  },
  "hold": null,
  "journeys": [
   {
    "journey": "cancel-subscription",
    "name": "Cancel subscription",
    "outcome": "completed",
    "title": "Cancel subscription: completed.",
    "tone": "ok",
    "startedAt": "2026-11-24T11:00:18Z",
    "endedAt": "2026-11-24T11:00:38Z",
    "missing": 0,
    "seqs": [
     2,
     3,
     4,
     5,
     6,
     7
    ],
    "beats": [
     {
      "says": "Clicked “Keep my plan”",
      "state": "done",
      "server": false,
      "at": "2026-11-24T11:00:18Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Changed “Sorry to see you go. Why are you leaving?”",
      "state": "done",
      "server": false,
      "at": "2026-11-24T11:00:25Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Clicked “Submit”",
      "state": "done",
      "server": false,
      "at": "2026-11-24T11:00:34Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Clicked “Confirm cancellation”",
      "state": "done",
      "server": false,
      "at": "2026-11-24T11:00:38Z",
      "requestId": "req_51c7",
      "note": "the server accepted it"
     },
     {
      "says": "Saved by the server",
      "state": "done",
      "server": true,
      "at": "2026-11-24T11:00:39Z",
      "requestId": "req_51c7",
      "note": null
     }
    ]
   }
  ],
  "entries": [
   {
    "type": "step",
    "seq": 1,
    "kind": "view",
    "source": "browser",
    "name": "/account/plan",
    "label": null,
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-24T11:00:00Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 2,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Keep my plan",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-24T11:00:18Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 3,
    "kind": "change",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Sorry to see you go. Why are you leaving?",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-24T11:00:25Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 4,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Submit",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-24T11:00:34Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 5,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Confirm cancellation",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-11-24T11:00:38Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 6,
    "kind": "response",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Confirm cancellation",
    "status": 200,
    "requestId": "req_51c7",
    "detail": {},
    "at": "2026-11-24T11:00:38Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 7,
    "kind": "event",
    "source": "server",
    "name": "cancel-subscription",
    "label": null,
    "status": null,
    "requestId": "req_51c7",
    "detail": {
     "ends": "end of billing period"
    },
    "at": "2026-11-24T11:00:39Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 8,
    "kind": "event",
    "source": "server",
    "name": "renewal-skipped",
    "label": null,
    "status": null,
    "requestId": null,
    "detail": {
     "reason": "subscription cancelled"
    },
    "at": "2026-11-26T11:00:39Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 9,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Viewed this trail",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.395454Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 10,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Downloaded the record",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.404946Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 11,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Downloaded the record",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:36.255562Z",
    "missing": null,
    "problem": false
   }
  ]
 },
 "edited/accounts/demo-3377/record": "ACTIVITY RECORD\nAccount: demo-3377\nPeriod: Nov 4, 2026 to Dec 3, 2026 (America/New_York)\nExported: Dec 3, 2026, 2:41:36 AM by admin\n\nSUMMARY\nThis trail failed its integrity check.\nStep 2 was changed after it was recorded. Do not rely on this trail until it is investigated.\n\nSEAL\nBroken. Step 2 was changed after it was recorded.\n\nTIMELINE (America/New_York)\nDec 2, 2026, 10:00:00 AM | Customer's browser | Opened /account/plan\nDec 2, 2026, 10:00:06 AM | Customer's browser | Clicked \"Keep my plan\" (cancel-subscription)\nDec 2, 2026, 10:00:10 AM | Customer's browser | Changed the field \"Sorry to see you go. Why are you leaving?\" (cancel-subscription), value not recorded\nDec 2, 2026, 10:00:13 AM | Customer's browser | Clicked \"Submit\" (cancel-subscription)\nDec 2, 2026, 10:00:18 AM | Customer's browser | Clicked \"Confirm cancellation\" (cancel-subscription)\nDec 2, 2026, 10:00:19 AM | Customer's browser | Server failed with error 500 to \"Confirm cancellation\" (cancel-subscription), request req_8f2a\n\nABOUT THIS RECORD\nBrowser steps are reported by the customer's browser and cover only the parts of the site the company tagged. Server steps are reported by the company's server. Nothing the customer typed or saw on screen is recorded. Browser steps can be lost, for example to an ad blocker or a dropped connection; lost steps appear as gaps. Browser times come from the customer's device, or from the server when the two differed by more than 5 minutes, such as a wrong clock or a late delivery. Each step is chained with SHA-256 when it is stored, so a later edit, removal or reordering breaks the seal.\n",
 "edited/accounts/demo-3377/trail": {
  "account": "demo-3377",
  "from": "2026-11-04T05:00:00Z",
  "to": "2026-12-04T05:00:00Z",
  "summary": {
   "tone": "fail",
   "title": "This trail failed its integrity check.",
   "detail": "Step 2 was changed after it was recorded. Do not rely on this trail until it is investigated.",
   "facts": [
    {
     "label": "Tagged actions",
     "value": "3",
     "state": "yes"
    },
    {
     "label": "Server errors",
     "value": "1",
     "state": "no"
    },
    {
     "label": "Missing steps",
     "value": "None",
     "state": "yes"
    }
   ],
   "ticket": "Account demo-3377: This trail failed its integrity check. Step 2 was changed after it was recorded. Do not rely on this trail until it is investigated. Evidence chain BROKEN."
  },
  "chain": {
   "intact": false,
   "checked": 1,
   "brokenAt": 2,
   "problem": "Step 2 was changed after it was recorded."
  },
  "hold": null,
  "journeys": [
   {
    "journey": "cancel-subscription",
    "name": "Cancel subscription",
    "outcome": "failed",
    "title": "Cancel subscription: failed at “Confirm cancellation”.",
    "tone": "fail",
    "startedAt": "2026-12-02T15:00:06Z",
    "endedAt": "2026-12-02T15:00:19Z",
    "missing": 0,
    "seqs": [
     2,
     3,
     4,
     5,
     6
    ],
    "beats": [
     {
      "says": "Clicked “Keep my plan”",
      "state": "done",
      "server": false,
      "at": "2026-12-02T15:00:06Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Changed “Sorry to see you go. Why are you leaving?”",
      "state": "done",
      "server": false,
      "at": "2026-12-02T15:00:10Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Clicked “Submit”",
      "state": "done",
      "server": false,
      "at": "2026-12-02T15:00:13Z",
      "requestId": null,
      "note": null
     },
     {
      "says": "Clicked “Confirm cancellation”",
      "state": "failed",
      "server": false,
      "at": "2026-12-02T15:00:18Z",
      "requestId": "req_8f2a",
      "note": "the server failed with error 500"
     },
     {
      "says": "Saved by the server",
      "state": "todo",
      "server": true,
      "at": null,
      "requestId": null,
      "note": null
     }
    ]
   }
  ],
  "entries": [
   {
    "type": "step",
    "seq": 1,
    "kind": "view",
    "source": "browser",
    "name": "/account/plan",
    "label": null,
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-02T15:00:00Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 2,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Keep my plan",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-02T15:00:06Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 3,
    "kind": "change",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Sorry to see you go. Why are you leaving?",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-02T15:00:10Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 4,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Submit",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-02T15:00:13Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 5,
    "kind": "click",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Confirm cancellation",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-02T15:00:18Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 6,
    "kind": "response",
    "source": "browser",
    "name": "cancel-subscription",
    "label": "Confirm cancellation",
    "status": 500,
    "requestId": "req_8f2a",
    "detail": {},
    "at": "2026-12-02T15:00:19Z",
    "missing": null,
    "problem": true
   },
   {
    "type": "step",
    "seq": 7,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Viewed this trail",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.508824Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 8,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Downloaded the record",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:35.517135Z",
    "missing": null,
    "problem": false
   },
   {
    "type": "step",
    "seq": 9,
    "kind": "access",
    "source": "system",
    "name": "admin",
    "label": "Downloaded the record",
    "status": null,
    "requestId": null,
    "detail": {},
    "at": "2026-12-03T07:41:36.361635Z",
    "missing": null,
    "problem": false
   }
  ]
 }
};
