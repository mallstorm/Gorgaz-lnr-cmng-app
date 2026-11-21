document.addEventListener('DOMContentLoaded', () => {
  const sendMetersFormClass = '.send__content__form.send-meters__content__form';
  const checkFormClass = '.send__content__form.check__content__form';
  const acceptFormClass = '.send__content__form.accept__content__form';

  initializeForm(sendMetersFormClass);

  function initializeForm(formSelector) {
    const form = document.querySelector(formSelector);

    const fields = form.querySelectorAll('.send__content__form__field');
    const submitButton = form.querySelector('.send__content__form__field_button');
    let isSubmitClicked = false;

    function validateForm() {
      let isFormValid = true;

      const branchInput = form.querySelector('.send__content__form__field input[name="branch"]');
      const requiredFields = branchInput.getAttribute('data-selected-id') === 'luganskgaz'
          ? fields
          : Array.from(fields).filter(formControl => formControl.querySelector('input').name !== 'uch');

      requiredFields.forEach((field) => {
        const input = field.querySelector('input:not([type="hidden"]), select');
        const comboboxSelected = field.querySelector('.send__content__form__field_combobox__selected');

        if (input) {
          const minLength = input.minLength || 0;
          const isValid =
              input.type === 'checkbox'
                  ? input.checked
                  : input.value.trim() !== '' && input.value.length >= minLength;

          if (!isValid) {
            isFormValid = false;
            if (isSubmitClicked) field.classList.add('invalid');
          } else {
            field.classList.remove('invalid');
          }
        } else if (comboboxSelected) {
          const combobox = field.querySelector('.send__content__form__field_combobox');
          const input = combobox.querySelector('input');
          const allOptions = combobox.querySelectorAll('li:not([data-no-results])');
          const currentValue = input.value.trim().toLowerCase();
          const isValid = Array.from(allOptions).some(opt =>
              opt.textContent.toLowerCase() === currentValue
          );

          if (!isValid) {
            isFormValid = false;
            if (isSubmitClicked) field.classList.add('invalid');
          } else {
            field.classList.remove('invalid');
          }
        }
      });

      submitButton.classList.toggle('disabled', !isFormValid);
      return isFormValid;
    }

    const comboboxes = form.querySelectorAll('.send__content__form__field_combobox');

    comboboxes.forEach((combobox) => {
      const selected = combobox.querySelector('.send__content__form__field_combobox__selected');
      const options = combobox.querySelector('.send__content__form__field_combobox__options');
      const allOptions = Array.from(options.querySelectorAll('li'));

      const searchInputContainer = document.createElement('li');
      searchInputContainer.setAttribute('data-search', 'true');
      searchInputContainer.classList.add('search-input-container');

      const searchInput = document.createElement('input');
      searchInput.type = 'text';
      searchInput.classList.add('combobox-search-input');
      searchInput.placeholder = 'Поиск...';

      searchInputContainer.appendChild(searchInput);
      !options.classList.contains('searchless') && options.prepend(searchInputContainer);

      const noResultsItem = document.createElement('li');
      noResultsItem.textContent = 'Нет данных';
      noResultsItem.setAttribute('data-no-results', 'true');
      noResultsItem.style.pointerEvents = 'none';
      noResultsItem.style.display = 'none';
      options.appendChild(noResultsItem);

      let highlightedOption = null;

      const updateOptionsVisibility = () => {
        const searchTerm = searchInput.value.trim().toLowerCase();
        const isOpen = combobox.classList.contains('open');

        let hasVisibleOptions = false;

        allOptions.forEach(option => {
          const isVisible =
              isOpen && option.textContent.toLowerCase().includes(searchTerm);
          option.style.display = isVisible ? 'block' : 'none';
          if (isVisible) hasVisibleOptions = true;
        });

        noResultsItem.style.display =
            (isOpen && searchTerm !== '' && !hasVisibleOptions) ? 'block' : 'none';

        if (highlightedOption) {
          highlightedOption.classList.remove('highlighted');
          highlightedOption = null;
        }
      };

      const highlightOption = (option) => {
        if (highlightedOption) {
          highlightedOption.classList.remove('highlighted');
        }
        if (option) {
          option.classList.add('highlighted');
          option.scrollIntoView({ block: 'nearest' });
        }
        highlightedOption = option;
      };

      const selectHighlightedOption = () => {
        if (highlightedOption) {
          selected.value = highlightedOption.textContent;
          combobox.classList.remove('open');
          combobox.classList.add('selected');
          validateForm();
        }
      };

      selected.addEventListener('keydown', (e) => {
        if (!combobox.classList.contains('open')) return;

        const visibleOptions = Array.from(allOptions).filter(opt =>
            opt.style.display === 'block'
        );

        switch(e.key) {
          case 'ArrowDown':
            e.preventDefault();
            if (!highlightedOption) {
              highlightOption(visibleOptions[0]);
            } else {
              const index = visibleOptions.indexOf(highlightedOption);
              highlightOption(visibleOptions[index + 1] || visibleOptions[0]);
            }
            break;

          case 'ArrowUp':
            e.preventDefault();
            if (!highlightedOption) {
              highlightOption(visibleOptions[visibleOptions.length - 1]);
            } else {
              const index = visibleOptions.indexOf(highlightedOption);
              highlightOption(visibleOptions[index - 1] || visibleOptions[visibleOptions.length - 1]);
            }
            break;

          case 'Enter':
            e.preventDefault();
            selectHighlightedOption();
            break;

          case 'Escape':
            combobox.classList.remove('open');
            updateOptionsVisibility();
            break;
        }
      });

      selected.addEventListener('click', () => {
        combobox.classList.toggle('open');
        updateOptionsVisibility();
      });

      searchInput.addEventListener('input', () => {
        updateOptionsVisibility();
      });

      options.addEventListener('click', (e) => {
        if (e.target.tagName === 'LI' &&
            !e.target.hasAttribute('data-no-results') &&
            !e.target.hasAttribute('data-search')) {

          const selectedId = e.target.getAttribute('data-id');

          selected.value = e.target.textContent;
          selected.setAttribute('data-selected-id', selectedId);

          const changeEvent = new Event('change', { bubbles: true });

          selected.dispatchEvent(changeEvent);

          combobox.classList.remove('open');
          combobox.classList.add('selected');
          validateForm();

          e.stopPropagation();
        }
      });

      selected.addEventListener('blur', (e) => {
        setTimeout(() => {
          if (!combobox.contains(document.activeElement)) {
            const currentValue = selected.value.trim().toLowerCase();
            const allOptions = combobox.querySelectorAll('li:not([data-no-results])');
            const isValid = Array.from(allOptions).some(opt =>
                opt.textContent.toLowerCase() === currentValue
            );

            if (!isValid) {
              selected.value = '';
              combobox.classList.remove('selected');
              validateForm();
            }
          }
        }, 200);
      });

      document.addEventListener('click', (e) => {
        if (!combobox.contains(e.target)) {
          combobox.classList.remove('open');
          updateOptionsVisibility();
        }
      });
    });

    fields.forEach((field) => {
      const input = field.querySelector('input:not([type="hidden"]), select');
      if (input) {
        input.addEventListener(input.type === 'checkbox' ? 'change' : 'input', validateForm);
      }
    });

    const formEl = form.querySelector('form');

    formEl.addEventListener('keydown', (e) => {
      if (e.key === 'Enter' && !e.isComposing) {
        e.preventDefault();
        submitButton.click();
      }
    });

    submitButton.addEventListener('click', (e) => {
      e.preventDefault();

      isSubmitClicked = true;

      if (validateForm()) {
        const branchInput = formEl.querySelector('.send__content__form__field input[name="branch"]');
        const branchMap = {
          'Луганскгаз': 'luganskgaz',
          'Херсонгаз': 'hersongaz',
          'Запорожгаз': 'zapozhgaz',
          'Донбассгаз': 'donbassgaz' // Добавлено
        };

        let base;

        for (const key in branchMap) {
          if (branchInput.value.includes(key)) {
            base = branchMap[key];
            break;
          }
        }

        const formData = new FormData(formEl);
        const formObject = {
          ...Object.fromEntries(formData.entries()),
          base,
        };

        const sessionObject = { ...formObject };

        delete sessionObject.captcha_code;
        delete sessionObject.captcha_word;

        formEl.classList.add('loading');
        formEl.classList.remove('invalid');

        sessionStorage.setItem('formData', JSON.stringify(sessionObject));
        sessionStorage.setItem('formTimestamp', Date.now().toString());

        fetch(formEl.action, {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
          },
          body: JSON.stringify(formObject),
        })
            .then(async (response) => {
              const result = await response.json();

              if (!response.ok) {
                const error = new Error('Request failed');
                error.result = result;
                throw error;
              }

              return result;
            })
            .then((res) => {
              formEl.classList.remove('loading');

              if (res.result === 'success') {
                form.style.display = 'none';

                const checkForm = document.querySelector(checkFormClass);

                checkForm.style.display = 'block';
                initializeCheckForm(res, formObject);
              }
            })
            .catch((err) => {
              formEl.classList.remove('loading');
              formEl.classList.add('invalid');

              const errMsgBox = form.querySelector('.error-container > span');
              const { error, captcha_code: captchaCode, link: captchaLink } = err.result;

              errMsgBox.innerHTML = error;

              const captchaBox = form.querySelector('#capthaCode');

              captchaBox.querySelector('input[name="captcha_code"]').value = captchaCode;
              captchaBox.querySelector('img').src = captchaLink;
            });
      }
    });

    const errMsgBtn = form.querySelector('.error-container > button');

    errMsgBtn.addEventListener('click', (e) => {
      e.preventDefault();

      formEl.classList.remove('invalid');
    });

    const savedData = sessionStorage.getItem('formData');
    const savedTimestamp = sessionStorage.getItem('formTimestamp');

    if (savedData && savedTimestamp) {
      const currentTime = Date.now();
      const timeDifference = (currentTime - parseInt(savedTimestamp, 10)) / (1000 * 60);

      if (timeDifference <= 10) {
        const parsedData = JSON.parse(savedData);

        fields.forEach((field) => {
          const input = field.querySelector('input, select');
          if (input && parsedData[input.name] !== undefined) {
            if (input.type === 'checkbox') {
              input.checked = parsedData[input.name] === 'on';
            } else {
              input.value = parsedData[input.name];
            }
          }
        });

        if (parsedData.base) {
          const branchInput = document.querySelector('.send__content__form__field input[name="branch"]');

          branchInput.setAttribute('data-selected-id', parsedData.base);
        }

        validateForm();
      } else {
        sessionStorage.removeItem('formData');
        sessionStorage.removeItem('formTimestamp');
      }
    }

    validateForm();
  }

  function initializeCheckForm(
      {
        abonentUuid,
        equipmUuid,
        beforeValue,
        pay
      },
      formValue
  ) {
    const form = document.querySelector(checkFormClass);

    if (!form) {
      return;
    }

    updateFieldValue(form, '#abonentUuid', abonentUuid);
    updateFieldValue(form, '#equipmUuid', equipmUuid);
    updateFieldValue(form, '#meter-old', beforeValue);
    updateFieldValue(form, '#meter-new', formValue['meter-reading']);
    updateFieldValue(form, '#account-number', formValue['account-number']);
    updateFieldValue(form, '#branch', formValue['branch']);
    updateFieldValue(form, '#section', formValue['uch']);
    updateFieldValue(form, '#data', formatDate(new Date()));

    function formatDate(date) {
      const formatter = new Intl.DateTimeFormat('ru-RU', {
        day: '2-digit',
        month: '2-digit',
        year: 'numeric',
      });

      return formatter.format(date).replace(/\./g, '.');
    }

    function formatMonthYearInPrepositional(date) {
      const formatter = new Intl.DateTimeFormat('ru-RU', {
        month: 'long',
        year: 'numeric',
      });

      const formattedDate = formatter.format(date);

      const monthsPrepositional = {
        'январь': 'январе',
        'февраль': 'феврале',
        'март': 'марте',
        'апрель': 'апреле',
        'май': 'мае',
        'июнь': 'июне',
        'июль': 'июле',
        'август': 'августе',
        'сентябрь': 'сентябре',
        'октябрь': 'октябре',
        'ноябрь': 'ноябре',
        'декабрь': 'декабре',
      };

      const monthYear = formattedDate.split(' ');
      const month = monthYear[0];
      const year = monthYear[1];
      const monthInPrepositional = monthsPrepositional[month];

      return `в ${monthInPrepositional} ${year} года`;
    }

    const checkPayment = document.querySelector('.accept__content__form .check-block');
    const today = new Date();

    const checkDate = new Date(today.getFullYear(), today.getMonth(), 1); // Первый день текущего месяца

    if (checkPayment) {
      checkPayment.querySelector('.check-block__payment').innerHTML
          = (+pay > 0)
          ? `По состоянию на ${formatDate(checkDate)} <span class="text-red">задолженность</span> за газоснабжение по ЛС № ${formValue['account-number']} составляла`
          : `По состоянию на ${formatDate(checkDate)} <span class="text-green">переплата</span> за газоснабжение по ЛС № ${formValue['account-number']}  составляла`;
      checkPayment.querySelector('.check-block__payment_sum').innerHTML = `<span class="${+pay > 0 ? 'text-red' : 'text-green'}">${Math.abs(+pay)} руб.</span>`
      checkPayment.querySelector('.check-block__description').innerHTML
          = `Просим учесть, что данная сумма указана без учёта оплат, произведенных Вами ${formatMonthYearInPrepositional(checkDate)}.`;

      // Кнопка «Оплатить за газ» → /oplata/ с префиллом (филиал + ЛС); сумму /oplata/ подставит сам
      const payBtn = document.getElementById('payFromReadings');
      if (payBtn) {
        const brText = (formValue['branch'] || '');
        const br = brText.indexOf('Луганск') > -1 ? 'luganskgaz'
                 : brText.indexOf('Херсон')  > -1 ? 'hersongaz'
                 : brText.indexOf('Запорож') > -1 ? 'zaporozhgaz'
                 : brText.indexOf('Донбасс') > -1 ? 'donbassgaz'
                 : '';
        const acc = (formValue['account-number'] || '').trim();
        payBtn.href = 'https://www.chmng.ru/oplata/?branch=' + encodeURIComponent(br) + '&account=' + encodeURIComponent(acc);
        payBtn.style.display = '';
      }
    }


    function updateFieldValue(form, selector, value) {
      const input = form.querySelector(selector);
      if (!input) {
        return;
      }

      if (selector === '#section' && !value) {
        input.parentElement.style.display = 'none'
        return;
      }

      input.value = value;

      const fieldContainer = input.parentNode;
      if (!fieldContainer || !fieldContainer.classList.contains('send__content__form__field')) {
        return;
      }

      const fieldValueSpan = fieldContainer.querySelector('.send__content__form__field_value');

      if (!fieldValueSpan) {
        return;
      }

      fieldValueSpan.innerText = value;
    }

    const submitButton = form.querySelector('button[type="submit"].send__content__form__field_button');

    submitButton.addEventListener('click', (e) => {
      e.preventDefault();

      const formEl = form.querySelector('form');

      const branchInput = formEl.querySelector('.send__content__form__field input[name="branch"]');
      const branchMap = {
        'Луганскгаз': 'luganskgaz',
        'Херсонгаз': 'hersongaz',
        'Запорожгаз': 'zapozhgaz',
        'Донбассгаз': 'donbassgaz' // Добавлено
      };

      let base;

      for (const key in branchMap) {
        if (branchInput.value.includes(key)) {
          base = branchMap[key];
          break;
        }
      }

      const formData = new FormData(formEl);
      const formObject = {
        ...Object.fromEntries(formData.entries()),
        base,
      };

      formEl.classList.add('loading');
      formEl.classList.remove('invalid');

      fetch(formEl.action, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(formObject),
      })
          .then((response) => {
            if (response.status === 400) {
              return response.json();
            }

            if (!response.ok) {
              throw new Error(`Ошибка HTTP: ${response.status}`);
            }

            return response.json();
          })
          .then((res) => {
            formEl.classList.remove('loading');
            form.style.display = 'none';

            const acceptForm = document.querySelector(acceptFormClass);

            acceptForm.style.display = 'block';
          })
          .catch((res) => {
            formEl.classList.remove('loading');
            formEl.classList.add('invalid');
          });
    })
  }


  function restrictSpecialCharacters(event) {
    const allowedChars = /^[a-zA-Z0-9а-яА-ЯёЁ\s]*$/;

    if (!allowedChars.test(event.data)) {
      event.preventDefault();
    }
  }

  document.querySelectorAll('input:not([type="hidden"])').forEach((input) => input.addEventListener('beforeinput', restrictSpecialCharacters));

  function onLuganskgazAccountNumberInput() {
    if (this.value.length > this.maxLength) {
      this.value = this.value.slice(0, this.maxLength)
    }
  }

  function showElements(input) {
    const hiddenInputs = document.querySelectorAll('.send__content__form__hidden_input');

    hiddenInputs.forEach(input => input.style.display = 'none');

    const isLuganskgaz = input.getAttribute('data-selected-id') === 'luganskgaz';

    const accountNumberInput = document.getElementById('account-number');

    if (isLuganskgaz) {
      accountNumberInput.addEventListener('input', onLuganskgazAccountNumberInput);
      accountNumberInput.setAttribute('minlength', '12');
      accountNumberInput.setAttribute('maxlength', '12');
      accountNumberInput.placeholder = "Номер лицевого счета"
    } else {
      accountNumberInput.removeEventListener('input', onLuganskgazAccountNumberInput);
      accountNumberInput.removeAttribute('minlength');
      accountNumberInput.removeAttribute('maxlength');
      accountNumberInput.placeholder = "Номер лицевого счета"
    }

    const inputsToShow = isLuganskgaz
        ? hiddenInputs
        : Array.from(hiddenInputs).filter(formControl => formControl.querySelector('input').name !== 'uch');

    inputsToShow.forEach(input => input.style.display = 'inline-flex');
  }

  // ===== Выбор счётчика (если по ЛС несколько рабочих счётчиков) =====
  function meterBaseFromBranch() {
    const bi = document.getElementById('branch');
    const val = bi ? (bi.value || '') : '';
    const branchMap = { 'Луганскгаз': 'luganskgaz', 'Херсонгаз': 'hersongaz', 'Запорожгаз': 'zapozhgaz', 'Донбассгаз': 'donbassgaz' };
    for (const k in branchMap) { if (val.includes(k)) return branchMap[k]; }
    return bi ? (bi.getAttribute('data-selected-id') || '') : '';
  }

  function resetMeterChooser() {
    const block = document.getElementById('meterChooserBlock');
    const sel = document.getElementById('meterSelect');
    const hid = document.getElementById('equipmUuidField');
    if (block) block.style.display = 'none';
    if (sel) sel.innerHTML = '';
    if (hid) hid.value = '';
  }

  function refreshMeterChooser() {
    const accEl = document.getElementById('account-number');
    const acc = accEl ? (accEl.value || '').trim() : '';
    const base = meterBaseFromBranch();
    const block = document.getElementById('meterChooserBlock');
    const sel = document.getElementById('meterSelect');
    const hid = document.getElementById('equipmUuidField');
    if (!block || !sel || !hid) return;
    if (!acc || !base) { resetMeterChooser(); return; }

    fetch('response.php', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ listMeters: 1, 'account-number': acc, base }),
    })
      .then((r) => r.json())
      .then((res) => {
        const meters = (res && res.meters) || [];
        if (meters.length > 1) {
          sel.innerHTML = '';
          meters.forEach((m) => {
            const o = document.createElement('option');
            o.value = m.uuid;
            o.textContent = (m.name ? m.name + ' — ' : '') + '№' + (m.serial || '');
            sel.appendChild(o);
          });
          hid.value = meters[0].uuid;
          block.style.display = 'block';
        } else {
          block.style.display = 'none';
          sel.innerHTML = '';
          hid.value = meters.length === 1 ? meters[0].uuid : '';
        }
      })
      .catch(() => { resetMeterChooser(); });
  }

  const accInputEl = document.getElementById('account-number');
  if (accInputEl) accInputEl.addEventListener('change', refreshMeterChooser);
  const meterSelectEl = document.getElementById('meterSelect');
  if (meterSelectEl) meterSelectEl.addEventListener('change', () => {
    const hid = document.getElementById('equipmUuidField');
    if (hid) hid.value = meterSelectEl.value;
  });

  const branchInput = document.getElementById('branch');

  !!branchInput.value && showElements(branchInput);
  branchInput.addEventListener('change', event => { resetMeterChooser(); showElements(event.target); });
});