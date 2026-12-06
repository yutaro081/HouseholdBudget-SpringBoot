// いつもの科目（設計書 2.3、issue 042）。取引の登録の画面だけで読み込む。
// 取引先を選んだとき、その選択肢の data-usual-category・data-usual-payment-method（前回の取引の科目と支払方法の ID。
// サーバーが画面を作るときに付けた）を読んで、空いている「明細 1 の科目」と「支払方法」の欄にだけ入れ、固定の文を見せる。
// - 手で選んだ欄・手で直した欄は変えない。この機能が入れた値のままの欄は、取引先を選び直したときに入れ直す
//   （矢印キーで取引先を動かすと、1 つ動くたびに change が起きるため）。
// - 取引先を「選択してください」に戻したとき、前回の取引がない取引先を選んだときは、入れた値のままの欄を空に戻し、文を隠す。
// - 「入れた値のまま」かは、入れた値を欄ごとに覚えておき、欄が今もその値かで決める（変数だけ。Q042-1）。
//   そのため、入力エラーで出し直した画面では、前に入った欄も「手で選んだ欄」と同じ扱いになる（手順書の、わかっている限界）。
// 画面を開いたときは何もしない。要素も文も作らない。文は HTML に書いてある固定の文（hidden を切り替えるだけ）。
// このファイルは固定で、利用者の入力をファイルの中に埋め込まない。サーバーとは通信しない。
(function () {
    'use strict';

    var vendor = document.getElementById('vendorId');
    var note = document.querySelector('[data-usual-note]');
    var slots = [
        { field: document.getElementById('lines0.categoryId'), attr: 'data-usual-category', filled: null },
        { field: document.getElementById('paymentMethodId'), attr: 'data-usual-payment-method', filled: null }
    ];
    if (!vendor || !note || !slots[0].field || !slots[1].field) {
        return;
    }

    // 欄の選択肢に、その値があるか（削除された科目などは入れない）。
    function isChoice(select, value) {
        for (var i = 0; i < select.options.length; i++) {
            if (select.options[i].value === value) {
                return true;
            }
        }
        return false;
    }

    function onVendorChange() {
        var option = vendor.options[vendor.selectedIndex];
        var put = false;
        slots.forEach(function (slot) {
            // この機能が入れた値のままか（手で触っていないか）
            var untouched = slot.filled !== null && slot.field.value === slot.filled;
            var wanted = option ? option.getAttribute(slot.attr) : null;
            if (wanted !== null && isChoice(slot.field, wanted) && (slot.field.value === '' || untouched)) {
                slot.field.value = wanted;
                slot.filled = wanted;
                put = true;
            } else if (untouched) {
                // 戻したとき・前回の取引がない取引先のとき：入れた値のままの欄を、空に戻す
                slot.field.value = '';
                slot.filled = null;
            } else if (slot.field.value !== slot.filled) {
                // 手で選んだ・直した欄は、もう覚えない
                slot.filled = null;
            }
        });
        note.hidden = !put;
    }

    vendor.addEventListener('change', onVendorChange);
})();
