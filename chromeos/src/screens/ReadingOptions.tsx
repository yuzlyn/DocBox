import {IconButton, RadioRow, Switch} from '../ui/components';
import {useApp} from '../state/app';
import {
  type AppSettings,
  READER_LINE_HEIGHT_MAX,
  READER_LINE_HEIGHT_MIN,
  READER_MARGIN_MAX,
  READER_MARGIN_MIN,
  READER_MARGIN_STEP,
} from '../settings/model';
import './library.css';
export function ReadingOptions({
  settings,
  updateSettings,
  pdf = false,
}: {
  settings: AppSettings;
  updateSettings: (change: Partial<AppSettings>) => void;
  pdf?: boolean;
}) {
  const {strings: s} = useApp();
  const mode = pdf
    ? settings.pdfMode
    : settings.readerMode === 'paged'
      ? 'paged'
      : settings.readerVertical
        ? 'scroll-h'
        : 'scroll-v';
  const key = pdf ? 'pdfMargin' : 'readerMargin';
  const margin = settings[key],
    min = pdf ? 0 : READER_MARGIN_MIN;
  const modes = {
    paged: s.readerModePaged,
    'scroll-v': s.readerModeScrollVertical,
    'scroll-h': s.readerModeScrollHorizontal,
  };
  return (
    <>
      <div className="sheet-rows">
        {(Object.keys(modes) as (keyof typeof modes)[]).map(value => (
          <RadioRow
            key={value}
            selected={mode === value}
            label={modes[value]}
            onClick={() =>
              updateSettings(
                pdf
                  ? {pdfMode: value}
                  : value === 'paged'
                    ? {readerMode: 'paged'}
                    : {
                        readerMode: 'scroll',
                        readerVertical: value === 'scroll-h',
                      },
              )
            }
          />
        ))}
      </div>
      {pdf ? (
        <div className="stepper">
          <span className="stepper-label t-body-large">{s.pdfRightToLeft}</span>
          <Switch
            checked={settings.pdfRightToLeft}
            label={s.pdfRightToLeft}
            onChange={pdfRightToLeft => updateSettings({pdfRightToLeft})}
          />
        </div>
      ) : (
        <Stepper
          label={s.readerLineHeight}
          value={`${(settings.readerLineHeightTenths / 10).toFixed(1)}`}
          onMinus={() =>
            updateSettings({
              readerLineHeightTenths: Math.max(
                READER_LINE_HEIGHT_MIN,
                settings.readerLineHeightTenths - 1,
              ),
            })
          }
          onPlus={() =>
            updateSettings({
              readerLineHeightTenths: Math.min(
                READER_LINE_HEIGHT_MAX,
                settings.readerLineHeightTenths + 1,
              ),
            })
          }
          minusDisabled={
            settings.readerLineHeightTenths <= READER_LINE_HEIGHT_MIN
          }
          plusDisabled={
            settings.readerLineHeightTenths >= READER_LINE_HEIGHT_MAX
          }
        />
      )}
      <Stepper
        label={s.readerMargin}
        value={String(margin)}
        onMinus={() =>
          updateSettings({[key]: Math.max(min, margin - READER_MARGIN_STEP)})
        }
        onPlus={() =>
          updateSettings({
            [key]: Math.min(READER_MARGIN_MAX, margin + READER_MARGIN_STEP),
          })
        }
        minusDisabled={margin <= min}
        plusDisabled={margin >= READER_MARGIN_MAX}
      />
      {!pdf && (
        <div className="stepper">
          <span className="stepper-label t-body-large">
            {s.readerCornerQuotes}
            <span
              className="t-body-small"
              style={{display: 'block', color: 'var(--md-on-surface-variant)'}}
            >
              {s.readerCornerQuotesHint}
            </span>
          </span>
          <Switch
            checked={settings.readerCornerQuotes}
            onChange={next => updateSettings({readerCornerQuotes: next})}
            label={s.readerCornerQuotes}
          />
        </div>
      )}
    </>
  );
}
export function Stepper({
  label,
  value,
  onMinus,
  onPlus,
  minusDisabled,
  plusDisabled,
}: {
  label: string;
  value: string;
  onMinus: () => void;
  onPlus: () => void;
  minusDisabled?: boolean;
  plusDisabled?: boolean;
}) {
  const {strings: s} = useApp();
  return (
    <div className="stepper">
      <span className="stepper-label t-body-large">{label}</span>
      <IconButton
        icon="close"
        label={`${label} −`}
        onClick={onMinus}
        disabled={minusDisabled}
      />
      <span className="stepper-value t-body-large">{value}</span>
      <IconButton
        icon="add"
        label={`${label} ＋`}
        onClick={onPlus}
        disabled={plusDisabled}
      />
      <span hidden>{s.done}</span>
    </div>
  );
}
