import type { ButtonHTMLAttributes } from 'react';
import { Link, type LinkProps } from 'react-router';
import styles from './Button.module.css';

/** Design system v1: one main button per screen; quiet for Cancel; outlined for a second choice. */
type Variant = 'main' | 'quiet' | 'outlined';

interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  readonly variant?: Variant;
}

interface ButtonLinkProps extends LinkProps {
  readonly variant?: Variant;
}

export function Button({ variant = 'main', className, type = 'button', ...rest }: ButtonProps) {
  return <button type={type} className={classes(variant, className)} {...rest} />;
}

/** A link that looks like a button – for a way somewhere (*Go to the start*), not an action. */
export function ButtonLink({ variant = 'main', className, ...rest }: ButtonLinkProps) {
  return <Link className={classes(variant, className)} {...rest} />;
}

function classes(variant: Variant, extra: string | undefined): string {
  return [styles.button, styles[variant], extra].filter(Boolean).join(' ');
}
