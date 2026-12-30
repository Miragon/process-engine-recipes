import { useEffect, useState, type ReactElement } from 'react';
import { api, type Application } from '../api/client.ts';
import { problemMessages } from '../api/problems.ts';
import { Messages } from '../ui/Messages.tsx';

const STATUS: Record<Application['status'], string> = {
  SUBMITTED: 'Submitted',
  IN_CREDIT_CHECK: 'In credit check',
  CONTRACT_SENT: 'Contract sent',
  REJECTED: 'Rejected'
};

/** How long to wait before asking again: the outcome arrives when the credit officer decided. */
const REFRESH_MS = 3000;

export function MyApplicationsPage(): ReactElement {
  const [applications, setApplications] = useState<Application[]>();
  const [errors, setErrors] = useState<string[]>([]);

  useEffect(() => {
    async function load(): Promise<void> {
      const { data, error, response } = await api.GET('/api/applications');
      if (data === undefined) {
        setErrors(problemMessages(error, response.status));
      } else {
        setApplications(data);
        setErrors([]);
      }
    }
    void load();
    const timer = window.setInterval(() => void load(), REFRESH_MS);
    return () => window.clearInterval(timer);
  }, []);

  return (
    <main className="page">
      <h1>My applications</h1>
      <Messages lines={errors} />
      {applications?.length === 0 && <p>You have not applied for a lease yet.</p>}
      {applications !== undefined && applications.length > 0 && (
        <table>
          <thead>
            <tr>
              <th>Process instance</th>
              <th>Bike model</th>
              <th>Lease term</th>
              <th>Monthly rate</th>
              <th>Status</th>
              <th>Reason</th>
            </tr>
          </thead>
          <tbody>
            {applications.map((application) => (
              <tr key={application.applicationId}>
                <td>{application.processInstanceKey ?? ''}</td>
                <td>{application.bikeModel}</td>
                <td>{application.leaseTerm} months</td>
                <td>{application.monthlyRate.toFixed(2)} EUR</td>
                <td>{STATUS[application.status]}</td>
                <td>{application.rejectionReason ?? ''}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </main>
  );
}
