package com.example.webview

/**
 * Lightweight live selection collector for BOTH Telegram Web A (`web.telegram.org/a/`)
 * and Telegram Web K (`web.telegram.org/k/`).
 *
 * - Captures every selected message's ID/caption as soon as it is selected.
 * - Never wipes collected items on Back, selection clear, or app backgrounding.
 * - When the user taps Copy in the native app, `window.__twClearCollected()` clears the
 *   collector and marks currently-checked DOM messages as ignored until unchecked so they
 *   are not immediately re-added.
 */
object TelegramSelectionTracker {
  fun script(bridgeName: String = TelegramWebConfig.SELECTION_BRIDGE_NAME): String = """
    (function() {
      var VERSION = 4;
      if (window.__twSelectionTrackerVersion === VERSION) return;
      window.__twSelectionTrackerVersion = VERSION;

      var BRIDGE = window.$bridgeName;
      var capturedMap = new Map();
      var ignoredAfterCopy = new Set();
      var lastReportedActive = 0;
      var lastSentSig = '';
      var scanTimer = null;

      function getMessageId(el) {
        if (!el) return '';
        var mid = el.getAttribute('data-message-id') || el.getAttribute('data-mid');
        if (mid) return String(mid);
        if (el.id) {
          var m = el.id.match(/message-?(-?\d+)/i);
          if (m) return m[1];
        }
        return '';
      }

      function findMessageNodeFromTarget(target) {
        if (!target || !target.closest) return null;
        return target.closest('.Message[data-message-id], .Message[id^="message"], .bubble[data-mid], [data-message-id], [data-mid]');
      }

      function getAllMessageNodes() {
        var nodes = document.querySelectorAll(
          '.Message[data-message-id], .Message[id^="message"], .bubble[data-mid]:not(.service):not(.is-date)'
        );
        if (nodes && nodes.length > 0) return nodes;
        return document.querySelectorAll('[data-message-id], [data-mid]');
      }

      function extractCleanText(el) {
        try {
          var textEl =
            el.querySelector('.text-content') ||
            el.querySelector('.translatable-message') ||
            el.querySelector('.message') ||
            el.querySelector('.caption');
          if (!textEl) return '';

          var clone = textEl.cloneNode(true);
          var junk = clone.querySelectorAll(
            '.MessageMeta, .message-views, .message-time, .time, .reactions, .Reactions, .reply-wrapper, .Reply, .ForwardedMessage, .forward-header'
          );
          for (var i = 0; i < junk.length; i++) {
            if (junk[i] && junk[i].parentNode) junk[i].parentNode.removeChild(junk[i]);
          }
          return (clone.innerText || clone.textContent || '')
            .replace(/\u200b/g, '')
            .replace(/\s+/g, ' ')
            .trim()
            .slice(0, 500);
        } catch (e) {
          return '';
        }
      }

      function getSelectionToolbarInfo() {
        var selectors = [
          '.MessageSelectToolbar',
          '.SelectionHeader',
          '.selection-wrapper',
          '.selection-container',
          '.SelectToolbar',
          '[class*="MessageSelect"]',
          '[class*="SelectionToolbar"]'
        ];
        for (var i = 0; i < selectors.length; i++) {
          var list = document.querySelectorAll(selectors[i]);
          for (var j = 0; j < list.length; j++) {
            var el = list[j];
            var t = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
            if (!t) continue;
            var m = t.match(/(\d+)\s+messages?\s+selected/i) || t.match(/(\d+)\s+selected/i);
            if (m) return { active: true, count: parseInt(m[1], 10) };
            if (t.length < 40 && /\d+/.test(t) && (
              el.classList.contains('MessageSelectToolbar') ||
              el.classList.contains('selection-container') ||
              el.classList.contains('selection-wrapper')
            )) {
              var numOnly = t.match(/\b(\d+)\b/);
              if (numOnly) return { active: true, count: parseInt(numOnly[1], 10) };
            }
          }
        }
        if (document.querySelectorAll('.message-select-control').length >= 2) {
          return { active: true, count: 0 };
        }
        if (document.querySelector('.has-selection, .is-in-selection-mode, .selection-mode, .in-selection-mode, .MessageList.select-mode, .MessageList.has-selection')) {
          return { active: true, count: 0 };
        }
        var counters = document.querySelectorAll('.MessageSelectToolbar-message-count, .selection-container-left, .selection-number');
        for (var k = 0; k < counters.length; k++) {
          var ct = (counters[k].innerText || counters[k].textContent || '').trim();
          var cm = ct.match(/(\d+)/);
          if (cm) return { active: true, count: parseInt(cm[1], 10) };
        }
        return { active: false, count: 0 };
      }

      function isTransparentBg(bg) {
        if (!bg) return true;
        var norm = bg.replace(/\s+/g, '').toLowerCase();
        return norm === 'transparent' || norm === 'rgba(0,0,0,0)' || norm === 'rgb(0,0,0,0)';
      }

      function isNodeSelected(el, barActive) {
        if (!el) return false;
        if (
          el.classList.contains('is-selected') ||
          el.classList.contains('selected') ||
          el.classList.contains('select-item-selected') ||
          el.getAttribute('data-selected') === 'true' ||
          el.getAttribute('aria-selected') === 'true'
        ) {
          return true;
        }
        var checkedInput = el.querySelector(
          '.bubble-select-checkbox input:checked, .checkbox-field input:checked, .message-select-control input:checked, input[type="checkbox"]:checked'
        );
        if (checkedInput) return true;

        var marked = el.querySelector(
          '.is-selected, .select-item-selected, .message-select-control.checked, .message-select-control.is-checked, .message-select-control .checked, .message-select-control .is-checked, .bubble-select-checkbox.checked, .bubble-select-checkbox.is-checked, .icon-check, .icon-select'
        );
        if (marked) {
          if (marked.classList.contains('icon-check')) {
            if (marked.closest('.message-select-control, .bubble-select-checkbox, .checkbox-field, .Checkbox')) {
              return true;
            }
          } else {
            return true;
          }
        }

        // Only query computed style when selection mode is active (zero scroll reflow otherwise!)
        if (barActive) {
          var ctrl = el.querySelector('.message-select-control');
          if (ctrl) {
            try {
              var s = window.getComputedStyle(ctrl);
              if (!isTransparentBg(s.backgroundColor)) return true;
              var sb = window.getComputedStyle(ctrl, '::before');
              if (sb && !isTransparentBg(sb.backgroundColor)) return true;
              var sa = window.getComputedStyle(ctrl, '::after');
              if (sa && !isTransparentBg(sa.backgroundColor)) return true;
              var inner = ctrl.firstElementChild;
              if (inner) {
                if (!isTransparentBg(window.getComputedStyle(inner).backgroundColor)) return true;
                var ib = window.getComputedStyle(inner, '::before');
                if (ib && !isTransparentBg(ib.backgroundColor)) return true;
                var iconEl = inner.querySelector && inner.querySelector('svg, i.icon-check');
                if (iconEl && parseFloat(window.getComputedStyle(iconEl).opacity || '1') > 0.2) return true;
              }
              var directIcon = ctrl.querySelector('svg, i');
              if (directIcon && parseFloat(window.getComputedStyle(directIcon).opacity || '1') > 0.2) return true;
            } catch (e) {}
          }
        }
        return false;
      }

      function emit(activeCount, force) {
        if (!BRIDGE || !BRIDGE.onItemsCaptured) return;
        var items = [];
        capturedMap.forEach(function(text, mid) {
          items.push({ mid: String(mid), text: String(text || '') });
        });
        var sig = activeCount + '|' + items.length + '|' + items.map(function(i) { return i.mid; }).join(',');
        if (!force && sig === lastSentSig) return;
        lastSentSig = sig;
        try {
          BRIDGE.onItemsCaptured(JSON.stringify({ activeCount: activeCount, items: items }));
        } catch (e) {}
      }

      function scanNow(forceEmit) {
        var toolbar = getSelectionToolbarInfo();
        var barActive = toolbar.active;

        // Zero overhead fast-exit during normal scrolling when selection mode is inactive
        if (!barActive && lastReportedActive === 0) {
          if (ignoredAfterCopy.size > 0) ignoredAfterCopy.clear();
          return;
        }

        if (!barActive) {
          // Selection exited (e.g. Back/clear) — do NOT wipe captured items on Android!
          lastReportedActive = 0;
          ignoredAfterCopy.clear();
          emit(0, true);
          return;
        }

        var nodes = getAllMessageNodes();
        var changed = false;
        for (var i = 0; i < nodes.length; i++) {
          var node = nodes[i];
          var mid = getMessageId(node);
          if (!mid) continue;
          if (isNodeSelected(node, true)) {
            if (ignoredAfterCopy.has(mid)) continue;
            var txt = extractCleanText(node);
            var existing = capturedMap.get(mid);
            if (existing === undefined || (txt && txt.length > existing.length)) {
              capturedMap.set(mid, txt);
              changed = true;
            }
          } else {
            // Unchecked node is no longer ignored if user picks it again later
            if (ignoredAfterCopy.has(mid)) {
              ignoredAfterCopy.delete(mid);
            }
          }
        }

        lastReportedActive = Math.max(toolbar.count, capturedMap.size);
        if (changed || forceEmit || toolbar.count > 0) {
          emit(toolbar.count, !!forceEmit);
        }
      }

      function scheduleScan() {
        if (scanTimer) clearTimeout(scanTimer);
        scanTimer = setTimeout(function() { scanNow(false); }, 200);
      }

      document.addEventListener('click', function(e) {
        var msgNode = findMessageNodeFromTarget(e.target);
        setTimeout(function() {
          if (msgNode) {
            var mid = getMessageId(msgNode);
            var toolbar = getSelectionToolbarInfo();
            if (mid && toolbar.active && isNodeSelected(msgNode, true) && !ignoredAfterCopy.has(mid)) {
              var txt = extractCleanText(msgNode);
              if (txt || !capturedMap.has(mid)) {
                capturedMap.set(mid, txt);
              }
            }
          }
          scanNow(true);
        }, 120);
      }, true);

      var observer = new MutationObserver(scheduleScan);
      if (document.body) {
        observer.observe(document.body, {
          childList: true,
          subtree: true,
          attributes: true,
          attributeFilter: ['class', 'aria-selected', 'data-selected']
        });
      }

      document.addEventListener('visibilitychange', function() {
        if (document.visibilityState === 'hidden') scanNow(true);
      });
      window.addEventListener('pagehide', function() {
        scanNow(true);
      });

      window.__twClearCollected = function() {
        capturedMap.clear();
        ignoredAfterCopy.clear();
        // Ignore currently checked DOM nodes so they don't instantly re-populate after Copy
        var nodes = getAllMessageNodes();
        var toolbar = getSelectionToolbarInfo();
        if (toolbar.active) {
          for (var i = 0; i < nodes.length; i++) {
            if (isNodeSelected(nodes[i], true)) {
              var mid = getMessageId(nodes[i]);
              if (mid) ignoredAfterCopy.add(mid);
            }
          }
        }
        lastReportedActive = 0;
        lastSentSig = '';
      };

      setTimeout(function() { scanNow(false); }, 600);
      setTimeout(function() { scanNow(false); }, 1800);
    })();
  """.trimIndent()
}
