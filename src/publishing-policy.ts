/**
 * Central publishing policy for the five managed media destinations.
 *
 * This module describes authorization only. It does not connect to Facebook,
 * YouTube, or any publishing provider and must not be treated as proof that an
 * external account is connected.
 */

export type PublishingAction = 'publish' | 'change_account_settings' | 'delete_published';
export type PublishingMode = 'direct' | 'approval_required' | 'user_defined_only';

export type PublishingDestination =
    | 'mersad_facebook'
    | 'mersad_youtube'
    | 'by_the_way'
    | 'betwqit_elmahalla'
    | 'tagammoa'
    | 'ahmed_belal';

export interface PublishingPolicy {
    destination: PublishingDestination;
    label: string;
    mode: PublishingMode;
    scope: string;
}

export interface PublishingRequest {
    destination: PublishingDestination;
    action: PublishingAction;
    contentWithinScope?: boolean;
    userDefinedContent?: boolean;
    userApproved?: boolean;
}

export interface PublishingDecision {
    allowed: boolean;
    reason: string;
    mode?: PublishingMode;
}

export const PUBLISHING_POLICIES: readonly PublishingPolicy[] = [
    {
        destination: 'mersad_facebook',
        label: 'مرصد الاقتصادية – Facebook',
        mode: 'direct',
        scope: 'المحتوى الاقتصادي والتحليلات والأسعار والسلع والطاقة والتعدين والمحاصيل.',
    },
    {
        destination: 'mersad_youtube',
        label: 'مرصد الاقتصادية – YouTube',
        mode: 'direct',
        scope: 'المحتوى الاقتصادي المرئي المخصص لقناة مرصد الاقتصادية.',
    },
    {
        destination: 'by_the_way',
        label: 'By the way',
        mode: 'direct',
        scope: 'المحتوى العام والرياضة والفن والفعاليات والاقتصاد والموضوعات العامة.',
    },
    {
        destination: 'betwqit_elmahalla',
        label: 'بتوقيت المحلة',
        mode: 'approval_required',
        scope: 'أخبار المحلة الكبرى والغربية والشأن العام والسياسة والرياضة والاقتصاد.',
    },
    {
        destination: 'tagammoa',
        label: 'حزب التجمع',
        mode: 'user_defined_only',
        scope: 'المحتوى والأنشطة التي يحددها المستخدم ويعتمدها فقط.',
    },
    {
        destination: 'ahmed_belal',
        label: 'النائب أحمد بلال البرلسي',
        mode: 'user_defined_only',
        scope: 'المحتوى والأنشطة التي يحددها المستخدم ويعتمدها فقط.',
    },
] as const;

/**
 * Fail-closed authorization check. Unknown destinations and all non-publishing
 * account actions are denied. Direct publishing permission is destination-
 * specific and never inherited by another page or channel.
 */
export function evaluatePublishingRequest(request: PublishingRequest): PublishingDecision {
    if (request.action !== 'publish') {
        return {
            allowed: false,
            reason: 'صلاحية النشر لا تشمل تغيير إعدادات الحساب أو حذف محتوى منشور.',
        };
    }

    const policy = PUBLISHING_POLICIES.find((item) => item.destination === request.destination);
    if (!policy) {
        return { allowed: false, reason: 'الوجهة غير معرّفة؛ تم رفض العملية افتراضيًا.' };
    }

    if (request.contentWithinScope !== true) {
        return {
            allowed: false,
            mode: policy.mode,
            reason: 'المحتوى غير مثبت أنه يقع ضمن اختصاص الوجهة.',
        };
    }

    if (policy.mode === 'direct') {
        return {
            allowed: true,
            mode: policy.mode,
            reason: 'النشر مسموح لهذه الوجهة فقط وضمن اختصاصها.',
        };
    }

    if (policy.mode === 'approval_required') {
        return request.userApproved === true
            ? { allowed: true, mode: policy.mode, reason: 'تم تسجيل الموافقة المطلوبة لهذه الوجهة.' }
            : { allowed: false, mode: policy.mode, reason: 'يلزم اعتماد المستخدم قبل النشر.' };
    }

    const explicitlyDefined = request.userDefinedContent === true && request.userApproved === true;
    return explicitlyDefined
        ? { allowed: true, mode: policy.mode, reason: 'المحتوى محدد ومعتمد من المستخدم.' }
        : {
            allowed: false,
            mode: policy.mode,
            reason: 'لا يُسمح إلا بالمحتوى الذي يحدده المستخدم ويعتمده صراحةً.',
        };
}
