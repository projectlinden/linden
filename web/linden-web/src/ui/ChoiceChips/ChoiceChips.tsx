import { useId } from 'react';
import styles from './ChoiceChips.module.css';

export interface Choice {
  readonly value: string;
  readonly label: string;
}

interface ChoiceChipsProps {
  /** The question above the chips – *Share with*. */
  readonly legend: string;
  /** Only screen readers hear the question – for a row whose meaning is plain to see (Stuen's filter). */
  readonly legendHidden?: boolean;
  readonly choices: readonly Choice[];
  readonly selected: string;
  readonly onSelect: (value: string) => void;
}

/**
 * Exactly one of a few choices, as a row of chips (design system v1 → Chip, the chosen state): the chosen one filled in
 * the action colour, the others outlined. Built from real radio buttons, so a screen reader hears *"Share with, radio
 * group, Family, selected, 1 of 2"* and the arrow keys move between them – the circles themselves are hidden.
 */
export function ChoiceChips({ legend, legendHidden = false, choices, selected, onSelect }: ChoiceChipsProps) {
  const name = useId();
  return (
    <fieldset className={styles.group}>
      <legend className={legendHidden ? styles.legendHidden : styles.legend}>{legend}</legend>
      <div className={styles.row}>
        {choices.map((choice) => (
          <label key={choice.value} className={styles.chip}>
            <input
              className={styles.radio}
              type="radio"
              name={name}
              value={choice.value}
              checked={choice.value === selected}
              onChange={() => {
                onSelect(choice.value);
              }}
            />
            {choice.label}
          </label>
        ))}
      </div>
    </fieldset>
  );
}
