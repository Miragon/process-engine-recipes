// The working area of a task: the claim card or the form, and the action bar below it.
import type { InitPayload, ResultPayload } from '@tasklist/form-protocol';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Check, CircleAlert, Inbox, LoaderCircle, Lock, RotateCw } from 'lucide-react';
import { useEffect, useRef, useState, type Ref } from 'react';
import { isProblem } from '../api/client';
import { api, refreshTask, reloadForm, useTaskForm, useUsers } from '../api/queries';
import type { Completion, FormData, HtmlFormView, JsonFormsView, Task } from '../api/types';
import { count, nameOf } from '../format';
import { FormFrame } from '../forms/FormFrame';
import { refusal } from '../forms/frameHost';
import { JsonForm } from '../forms/LazyJsonForm';
import { useJsonFormState } from '../forms/useJsonFormState';
import { useSession } from '../session';
import { Button } from '../ui/Button';
import { Icon } from '../ui/Icon';
import { StatusBox } from '../ui/StatusBox';
import { useToast } from '../ui/toast';
import { ActionBar } from './ActionBar';
import { completionSent, completionSettled, useCompleting } from './completions';
import { useTaskCommands } from './useTaskCommands';

/** Claim and unclaim from the work area; afterwards the focus moves to what takes the place of the button. */
interface Handover {
  claim: () => void;
  unclaim: () => void;
  claiming: boolean;
  unclaiming: boolean;
}

export function TaskWork({ task }: { task: Task }) {
  const { userId } = useSession();
  const [preview, setPreview] = useState(false);
  const commands = useTaskCommands(task);
  const open = task.state === 'OPEN';
  const completing = useCompleting(task.userTaskKey, open);
  const mine = task.assignee !== null && task.assignee !== undefined && task.assignee === userId;
  // Once the task is the user's, "Show form" has done its job: handing the task back brings the claim card back.
  if (mine && preview) setPreview(false);
  const showForm = !open || mine || preview;
  const form = useTaskForm(task, showForm);
  const formShown = showForm && form.data !== undefined;

  const work = useRef<HTMLDivElement>(null);
  const card = useRef<HTMLDivElement>(null);
  const focusNext = useRef<'form' | 'card' | null>(null);
  useEffect(() => {
    if (focusNext.current === 'form' && formShown) {
      focusNext.current = null;
      work.current?.focus();
    } else if (focusNext.current === 'card' && !showForm) {
      focusNext.current = null;
      card.current?.focus();
    }
  }, [formShown, showForm]);

  // The focus target is set before the command goes out: the task-changed event can show the change before its answer.
  const forgetFocus = () => {
    focusNext.current = null;
  };
  const handover: Handover = {
    claim: () => {
      focusNext.current = showForm ? null : 'form';
      commands.claim.mutate(undefined, { onError: forgetFocus });
    },
    unclaim: () => {
      focusNext.current = 'card';
      commands.unclaim.mutate(undefined, { onError: forgetFocus });
    },
    claiming: commands.claim.isPending,
    unclaiming: commands.unclaim.isPending,
  };

  if (!showForm) {
    return (
      <ClaimCard
        ref={card}
        task={task}
        handover={handover}
        onPreview={() => {
          setPreview(true);
        }}
      />
    );
  }
  if (form.isPending) return <FormPending failure={form.failureReason} />;
  if (form.isError) {
    return (
      <StatusBox
        tone="danger"
        title="Couldn't load the form"
        actions={
          <Button size="sm" icon={RotateCw} onClick={() => void form.refetch()}>
            Retry
          </Button>
        }
      >
        {form.error.message}
      </StatusBox>
    );
  }
  const readOnly = form.data.readOnly || !open || !mine;
  return (
    <div className="work" ref={work} tabIndex={-1} role="group" aria-label={`Form of ${task.name}`}>
      {form.data.type === 'json-forms' ? (
        <JsonTaskForm key={`${form.data.formRef} ${form.data.readOnly ? 'read-only' : 'editable'}`} task={task} form={form.data} readOnly={readOnly} completing={completing} handover={handover} />
      ) : (
        <HtmlTaskForm task={task} form={form.data} readOnly={readOnly} completing={completing} handover={handover} />
      )}
    </div>
  );
}

interface ClaimCardProps {
  task: Task;
  handover: Handover;
  onPreview: () => void;
  ref: Ref<HTMLDivElement>;
}

/** Shown instead of the form while the task is not the user's: claim it, or look at the form first. */
function ClaimCard({ task, handover, onPreview, ref }: ClaimCardProps) {
  const { data: users } = useUsers();
  const canClaim = task.actions.includes('CLAIM');
  const [title, help] = canClaim
    ? ['Claim the task to work on its form.', 'Only the assignee can complete it.']
    : task.assignee
      ? [`${nameOf(task.assignee, users)} works on this task.`, 'Only the assignee can complete it.']
      : [`Only members of ${task.candidateGroups.join(', ') || 'its candidate groups'} can work on this task.`, 'You can still look at its form.'];
  return (
    <div className="claim-card" ref={ref} tabIndex={-1}>
      <Icon of={Inbox} size={22} />
      <p>
        <strong>{title}</strong>
        <br />
        <span className="muted">{help}</span>
      </p>
      <div className="claim-card__actions">
        {canClaim && (
          <Button variant="primary" busy={handover.claiming} onClick={handover.claim}>
            Claim task
          </Button>
        )}
        <Button variant="ghost" onClick={onPreview}>
          Show form
        </Button>
      </div>
    </div>
  );
}

/** Loading, or waiting while the task manager still synchronizes the task with Camunda (503 with Retry-After). */
function FormPending({ failure }: { failure: Error | null }) {
  if (isProblem(failure, 503)) {
    return (
      <StatusBox tone="info" title="The form is not ready yet">
        {`${failure.code === 'SYNCING' ? 'The task manager is still synchronizing the task with Camunda.' : failure.detail} ` +
          `The tasklist asks again in ${String(failure.retryAfter ?? 2)} s.`}
      </StatusBox>
    );
  }
  return (
    <div className="card form-skeleton" aria-busy="true" aria-label="Loading the form">
      <span className="skeleton skeleton--title" />
      <span className="skeleton skeleton--field" />
      <span className="skeleton skeleton--field" />
      <span className="skeleton skeleton--field skeleton--short" />
    </div>
  );
}

/** Unclaim for the assignee, Claim while looking at the form of a task the user may claim. */
function TaskButtons({ task, handover, completing }: { task: Task; handover: Handover; completing: boolean }) {
  const { userId } = useSession();
  // Camunda refuses an unclaim while the task completes.
  if (completing) return task.actions.includes('UNCLAIM') ? <Button disabled>Unclaim</Button> : null;
  if (task.actions.includes('UNCLAIM')) {
    return (
      <Button busy={handover.unclaiming} onClick={handover.unclaim}>
        Unclaim
      </Button>
    );
  }
  if (task.actions.includes('CLAIM')) {
    return (
      <Button variant="primary" busy={handover.claiming} onClick={handover.claim}>
        Claim task
      </Button>
    );
  }
  if (task.state !== 'OPEN' && task.assignee === userId) return <Button disabled>Unclaim</Button>;
  return null;
}

const COMPLETING = { text: 'Waiting for Camunda to complete the task', icon: LoaderCircle };

function readOnlyHint(task: Task) {
  if (task.state === 'CANCELED') return { text: 'Read-only: the task was canceled', icon: Lock };
  if (task.state === 'COMPLETED') return { text: 'Read-only: the task was completed', icon: Lock };
  // The assignee's own task: its application takes no more changes, but the engine has not closed the task yet.
  if (task.actions.includes('COMPLETE')) return { text: 'Read-only: the task is about to close', icon: Lock };
  return { text: 'Read-only: claim the task to change it', icon: Lock };
}

/**
 * Completion and draft of the open task. Toasts and reloads hang on the mutations themselves, so they also happen
 * when the task-changed event of the completion arrives first and the form is already gone.
 */
function useCompletion(task: Task) {
  const client = useQueryClient();
  const toast = useToast();
  const refused = (error: Error) => {
    if (!isProblem(error, 409) && !isProblem(error, 403)) return;
    // A task that was completed or canceled meanwhile shows its new state. Its application knows it before the process
    // does: then the task is still open, and only its form turns read-only. The toast outlives the form that changes.
    refreshTask(client, task);
    reloadForm(client, task.userTaskKey);
    toast({ tone: 'danger', message: error.message });
  };
  const complete = useMutation({
    mutationFn: (data: FormData) => api.complete(task.userTaskKey, data),
    // From the moment it goes out until the task has closed nothing may be sent again, after a 202 also while the
    // application still has to pass the completion on to Camunda. A refused completion unlocks the form again.
    onMutate: () => {
      completionSent(task.userTaskKey);
    },
    onSuccess: (outcome: Completion) => {
      refreshTask(client, task);
      toast({
        tone: 'success',
        message:
          outcome === 'completed'
            ? `${task.name} completed.`
            : `${task.name} submitted. The task closes once Camunda has completed it.`,
      });
    },
    onError: (error) => {
      completionSettled(task.userTaskKey);
      refused(error);
    },
  });
  const draft = useMutation({
    mutationFn: (data: FormData) => api.saveDraft(task.userTaskKey, data),
    onSuccess: () => {
      toast({ tone: 'success', message: 'Draft saved.' });
    },
    onError: refused,
  });
  return { complete, draft };
}

interface TaskFormProps<F> {
  task: Task;
  form: F;
  readOnly: boolean;
  /** A completion of the task is on its way. */
  completing: boolean;
  handover: Handover;
}

function JsonTaskForm({ task, form, readOnly, completing, handover }: TaskFormProps<JsonFormsView>) {
  const state = useJsonFormState(form.data);
  const { complete, draft } = useCompletion(task);
  const [failed, setFailed] = useState<'complete' | 'draft'>('complete');
  const sending = complete.isPending || draft.isPending;
  const editable = !readOnly && !completing && task.actions.includes('COMPLETE');

  const submit = () => {
    complete.mutate(state.data, {
      onSuccess: () => {
        state.accept();
      },
      onError: (error) => {
        setFailed('complete');
        if (isProblem(error)) state.reject(error);
      },
    });
  };
  const saveDraft = () => {
    draft.mutate(state.data, {
      onSuccess: () => {
        state.accept();
      },
      onError: (error) => {
        setFailed('draft');
        if (isProblem(error)) state.reject(error);
      },
    });
  };

  const hint =
    state.attention > 0
      ? { text: `${count(state.attention, 'field')} ${state.attention === 1 ? 'needs' : 'need'} attention`, icon: CircleAlert, tone: 'danger' as const }
      : completing
        ? COMPLETING
        : readOnly
          ? readOnlyHint(task)
          : undefined;
  const closed = task.state !== 'OPEN';

  return (
    <>
      <div className="card form-card">
        <JsonForm form={form} data={state.data} readOnly={readOnly || completing || sending} errors={state.errors} onChange={state.change} />
      </div>
      <ActionBar
        notice={
          state.rejection && (
            <StatusBox tone="danger" title={failed === 'draft' ? "Couldn't save the draft" : "Couldn't complete the task"}>
              {state.rejection.detail}
            </StatusBox>
          )
        }
        start={<TaskButtons task={task} handover={handover} completing={completing} />}
        hint={hint}
        end={
          editable ? (
            <>
              {form.draftable && (
                <Button busy={draft.isPending} disabled={complete.isPending} onClick={saveDraft}>
                  Save draft
                </Button>
              )}
              <Button variant="primary" icon={Check} busy={complete.isPending} disabled={draft.isPending} onClick={submit}>
                Complete task
              </Button>
            </>
          ) : closed || completing ? (
            <Button variant="primary" icon={Check} disabled>
              Complete task
            </Button>
          ) : undefined
        }
      />
    </>
  );
}

function HtmlTaskForm({ task, form, readOnly, completing, handover }: TaskFormProps<HtmlFormView>) {
  const { complete, draft } = useCompletion(task);
  const locked = readOnly || completing;
  const init: InitPayload = { formRef: form.formRef, mode: 'task', data: form.data, readOnly: locked, draftable: form.draftable && !locked };

  const answer = async (send: () => Promise<string>): Promise<ResultPayload> => {
    try {
      return { ok: true, message: await send() };
    } catch (error) {
      return refusal(error);
    }
  };
  const onSubmit = (data: FormData) =>
    answer(async () => ((await complete.mutateAsync(data)) === 'completed' ? 'Task completed.' : 'Submitted. The task closes once Camunda has completed it.'));
  const onDraft = (data: FormData) =>
    answer(async () => {
      await draft.mutateAsync(data);
      return 'Draft saved.';
    });

  const startButtons = <TaskButtons task={task} handover={handover} completing={completing} />;
  return (
    <>
      <FormFrame
        // A new frame for a form that turned read-only, so its next `init` says so. While a completion is on its way
        // the frame stays: it locks itself after its submit, and the host answers anything further with ok: false.
        key={readOnly ? 'read-only' : 'editable'}
        domain={task.domain}
        domainLabel={task.domainLabel}
        init={init}
        title={`${task.name}: form of ${task.domainLabel}`}
        onSubmit={onSubmit}
        onDraft={onDraft}
      />
      <ActionBar start={startButtons} hint={completing ? COMPLETING : readOnly ? readOnlyHint(task) : { text: 'Complete the task in its form', icon: Check }} />
    </>
  );
}
